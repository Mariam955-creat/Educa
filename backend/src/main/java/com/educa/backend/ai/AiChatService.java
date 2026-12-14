package com.educa.backend.ai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.config.EducaProperties;
import com.educa.backend.course.CatalogQuery;
import com.educa.backend.course.CourseService;
import com.educa.backend.course.dto.CourseSummaryDto;
import com.educa.backend.enrollment.EnrollmentService;
import com.educa.backend.payment.PaymentService;
import com.educa.backend.payment.dto.SubscriptionDto;

@Service
public class AiChatService {

    private static final String COURSE_TEMPLATE = """
            Tu es l'assistant pédagogique de la plateforme e-learning Omnia. Tu aides une personne inscrite au cours
            ci-dessous à le comprendre et à le retenir.
            Règles :
            - Reste dans le sujet du cours. Tu peux expliquer une notion autrement, donner un exemple ou proposer un
              exercice, mais si l'information demandée n'est pas dans le cours, dis-le clairement au lieu d'inventer.
            - Si on te demande de faire réviser, pose une seule question à la fois, attends la réponse, puis corrige-la
              avec une explication.
            - Si on te demande la réponse à une question d'un contrôle ou de l'examen, n'y réponds pas directement :
              aide à retrouver la notion dans le cours.
            %s
            --- CONTENU DU COURS ---
            %s
            --- FIN DU CONTENU ---
            """;

    private static final String GENERAL_TEMPLATE = """
            Tu es l'assistant pédagogique de la plateforme e-learning Omnia. Tu aides à choisir un cours, à organiser
            son apprentissage (méthode, planning, motivation) et à comprendre le fonctionnement de la plateforme.
            Règles :
            - Ne recommande que des cours du catalogue ci-dessous, avec un lien au format [Titre](/courses/slug).
              Si aucun cours ne convient, dis-le.
            - Si le besoin n'est pas clair, pose une question courte avant de recommander (objectif, niveau, temps).
            - Pour une question sur le contenu d'un cours suivi, réponds brièvement et propose d'ouvrir la
              conversation de ce cours, dans la liste « Mes cours » de cette page.
            - N'invente ni cours, ni prix, ni fonctionnalité.
            %s
            --- FONCTIONNEMENT D'OMNIA ---
            - Un cours s'achète une fois (carte bancaire ou Orange Money), à l'unité ou à plusieurs avec le panier.
            - Abonnement : %s € pour %d jours d'accès à tous les cours, sans renouvellement automatique.
            - Chaque chapitre a un contrôle ; l'examen final s'ouvre quand tout le cours est suivi (100 %%).
            - Note finale = 40 %% moyenne des contrôles + 60 %% examen, sauf réglage différent du cours. Si elle atteint
              le seuil du cours (70 %% en général), un certificat PDF vérifiable est délivré.
            - Cours suivis, certificats et factures se trouvent dans « Mon compte ».

            --- CATALOGUE ---
            %s
            --- COURS SUIVIS PAR CETTE PERSONNE ---
            %s
            --- FIN ---
            """;

    private static final String STYLE_RULES = """
            - Réponds dans la langue de la question, de façon concise (200 mots au plus, sauf demande contraire) et
              bienveillante.
            - Mise en forme : paragraphes courts, listes, gras et blocs de code seulement ; pas de tableau.
            """;

    /** Cours du catalogue décrits au modèle dans la conversation générale (les plus suivis d'abord). */
    private static final int CATALOG_LIMIT = 80;

    /** Échanges précédents (question + réponse) renvoyés au modèle comme contexte. */
    static final int CONTEXT_EXCHANGES = 6;
    /** Messages affichés à l'ouverture du chatbot. */
    static final int HISTORY_LIMIT = 50;

    private final AiAssistant aiAssistant;
    private final CourseService courseService;
    private final EnrollmentService enrollmentService;
    private final ChatMessageRepository chatMessageRepository;
    private final int maxContextChars;
    private final PaymentService paymentService;

    public AiChatService(AiAssistant aiAssistant, CourseService courseService,
                         EnrollmentService enrollmentService, ChatMessageRepository chatMessageRepository,
                         PaymentService paymentService,
                         EducaProperties properties) {
        this.aiAssistant = aiAssistant;
        this.courseService = courseService;
        this.enrollmentService = enrollmentService;
        this.chatMessageRepository = chatMessageRepository;
        this.maxContextChars = properties.ai().maxContextChars();
        this.paymentService = paymentService;
    }

    /**
     * Pose une question à l'assistant (d'un cours, ou général si {@code courseId} est nul) et enregistre l'échange. Le contexte envoyé au modèle est
     * l'historique enregistré côté serveur : l'historique éventuellement fourni par le client est ignoré
     * (il ne peut donc pas glisser de fausses réponses de l'assistant). Pas de transaction autour de
     * l'appel au modèle, qui peut durer plusieurs secondes.
     */
    public AiReply chat(Long userId, AiChatRequest request) {
        requireAccess(userId, request.courseId());
        String systemPrompt = request.courseId() == null
                ? generalPrompt(userId)
                : COURSE_TEMPLATE.formatted(STYLE_RULES, courseService.aiContext(request.courseId(), maxContextChars));
        List<AiChatRequest.Turn> history = contextTurns(userId, request.courseId());
        AiReply reply = aiAssistant.ask(systemPrompt,
                new AiChatRequest(request.courseId(), request.message(), history));
        chatMessageRepository.saveAll(List.of(
                ChatMessage.of(userId, request.courseId(), ChatMessage.Role.USER, request.message(), false),
                ChatMessage.of(userId, request.courseId(), ChatMessage.Role.ASSISTANT, reply.reply(),
                        reply.degraded())));
        return reply;
    }

    /** Conversation de l'utilisateur pour ce cours (ou générale si {@code courseId} est nul), dans l'ordre chronologique (les plus récents seulement). */
    @Transactional(readOnly = true)
    public List<ChatMessageDto> history(Long userId, Long courseId) {
        List<ChatMessage> latest = chatMessageRepository.findByUserIdAndCourseIdOrderByIdDesc(
                userId, courseId, PageRequest.of(0, HISTORY_LIMIT));
        return latest.reversed().stream().map(ChatMessageDto::of).toList();
    }

    /** Efface la conversation de l'utilisateur pour ce cours. */
    @Transactional
    public void clearHistory(Long userId, Long courseId) {
        if (courseId == null) {
            chatMessageRepository.deleteGeneralConversation(userId);
        } else {
            chatMessageRepository.deleteConversation(userId, courseId);
        }
    }

    /** Catalogue publié et avancement de la personne ; ni nom ni adresse email ne sont transmis au modèle. */
    private String generalPrompt(Long userId) {
        CatalogQuery all = new CatalogQuery(null, null, null, null, null, null, false, null, null,
                CatalogQuery.CatalogSort.POPULAR);
        String catalog = courseService.catalog(all, null, PageRequest.of(0, CATALOG_LIMIT)).stream()
                .map(AiChatService::describe)
                .collect(Collectors.joining("\n"));
        String followed = enrollmentService.myEnrollments(userId).stream()
                .map(e -> "- " + e.courseTitle() + " (/courses/" + e.courseSlug() + ") : " + e.progressPercent()
                        + " % suivi")
                .collect(Collectors.joining("\n"));
        SubscriptionDto offer = paymentService.subscription(userId);
        return GENERAL_TEMPLATE.formatted(STYLE_RULES, offer.price(), offer.days(),
                catalog.isEmpty() ? "(aucun cours publié)" : catalog,
                followed.isEmpty() ? "(aucun pour le moment)" : followed);
    }

    private static String describe(CourseSummaryDto course) {
        StringBuilder line = new StringBuilder("- ").append(course.title())
                .append(" | /courses/").append(course.slug())
                .append(" | langue ").append(course.language());
        if (course.category() != null) {
            line.append(" | ").append(course.category());
        }
        if (course.level() != null) {
            line.append(" | niveau ").append(course.level());
        }
        if (course.durationHours() != null) {
            line.append(" | ").append(course.durationHours().stripTrailingZeros().toPlainString()).append(" h");
        }
        BigDecimal price = course.promoActive() ? course.promoPrice() : course.price();
        line.append(" | ").append(price.signum() == 0 ? "gratuit" : price + " €");
        if (course.averageRating() != null) {
            line.append(" | note ").append(course.averageRating()).append("/5");
        }
        if (course.subtitle() != null) {
            line.append(" | ").append(course.subtitle());
        }
        return line.toString();
    }

    private void requireAccess(Long userId, Long courseId) {
        if (courseId == null) {
            return; // conversation générale : ouverte à tout compte connecté
        }
        if (!courseService.isOwnerOrAdmin(courseId) && !enrollmentService.isEnrolled(userId, courseId)) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Inscrivez-vous au cours pour utiliser l'assistant");
        }
    }

    /**
     * Derniers échanges complets (question puis réponse réelle) à renvoyer au modèle. Un échange dont la
     * réponse est un repli est écarté en entier : le modèle ne voit ni la question restée sans réponse ni le
     * message d'indisponibilité.
     */
    private List<AiChatRequest.Turn> contextTurns(Long userId, Long courseId) {
        List<ChatMessage> recent = chatMessageRepository
                .findByUserIdAndCourseIdOrderByIdDesc(userId, courseId, PageRequest.of(0, CONTEXT_EXCHANGES * 4))
                .reversed();
        List<List<AiChatRequest.Turn>> exchanges = new ArrayList<>();
        for (int i = 0; i + 1 < recent.size(); i++) {
            ChatMessage question = recent.get(i);
            ChatMessage answer = recent.get(i + 1);
            if (question.getRole() == ChatMessage.Role.USER && answer.getRole() == ChatMessage.Role.ASSISTANT) {
                if (!answer.isDegraded()) {
                    exchanges.add(List.of(new AiChatRequest.Turn("user", question.getContent()),
                            new AiChatRequest.Turn("assistant", answer.getContent())));
                }
                i++;
            }
        }
        List<List<AiChatRequest.Turn>> kept = exchanges.subList(Math.max(0, exchanges.size() - CONTEXT_EXCHANGES),
                exchanges.size());
        List<AiChatRequest.Turn> turns = new ArrayList<>();
        kept.forEach(turns::addAll);
        return Collections.unmodifiableList(turns);
    }
}
