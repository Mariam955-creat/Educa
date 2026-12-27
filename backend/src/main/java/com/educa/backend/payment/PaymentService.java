package com.educa.backend.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Currency;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.YearlySequence;
import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ConflictException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.common.pdf.PdfDocuments;
import com.educa.backend.config.EducaProperties;
import com.educa.backend.course.Course;
import com.educa.backend.course.CourseService;
import com.educa.backend.payment.dto.AdminPaymentDto;
import com.educa.backend.payment.dto.CartCheckoutRequest;
import com.educa.backend.payment.dto.CheckoutRequest;
import com.educa.backend.payment.dto.CheckoutResponse;
import com.educa.backend.payment.dto.InstructorSaleDto;
import com.educa.backend.payment.dto.InvoiceDto;
import com.educa.backend.payment.dto.SchoolLicenseCheckout;
import com.educa.backend.payment.dto.SubscriptionDto;
import com.educa.backend.user.UserService;
import com.educa.backend.user.dto.UserDto;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final UserService userService;
    private final CourseService courseService;
    private final PdfDocuments pdfDocuments;
    private final PaymentGateway stripeGateway;
    private final EducaProperties educaProperties;
    private final SubscriptionUsageProvider subscriptionUsage;
    private final ApplicationEventPublisher events;
    private final SchoolLicenseShareProvider schoolShares;
    /** Prix d'un pass d'abonnement et durée d'accès accordée (educa.subscription.*). */
    private final BigDecimal subscriptionPrice;
    private final int subscriptionDays;

    public PaymentService(PaymentRepository paymentRepository, UserService userService, CourseService courseService,
                          PdfDocuments pdfDocuments,
                          @Qualifier("stripeGateway") PaymentGateway stripeGateway,
                          EducaProperties educaProperties, SubscriptionUsageProvider subscriptionUsage,
                          ApplicationEventPublisher events, @org.springframework.context.annotation.Lazy SchoolLicenseShareProvider schoolShares,
                          @Value("${educa.subscription.monthly-price:39.99}") BigDecimal subscriptionPrice,
                          @Value("${educa.subscription.days:30}") int subscriptionDays) {
        this.paymentRepository = paymentRepository;
        this.userService = userService;
        this.courseService = courseService;
        this.pdfDocuments = pdfDocuments;
        this.stripeGateway = stripeGateway;
        this.educaProperties = educaProperties;
        this.subscriptionUsage = subscriptionUsage;
        this.events = events;
        this.schoolShares = schoolShares;
        this.subscriptionPrice = subscriptionPrice;
        this.subscriptionDays = subscriptionDays;
    }

    @Transactional
    public CheckoutResponse startCheckout(Long userId, Long courseId, CheckoutRequest request) {
        userService.forbidManagedAccount(userId, "Un compte élève ne peut pas acheter : crée un compte personnel pour acheter d'autres cours");
        Course course = requirePurchasable(courseId);
        return checkoutCourses(userId, List.of(course), request.provider(), "/courses/" + course.getSlug());
    }

    /**
     * Démarre le paiement du panier : une seule redirection chez le prestataire, puis un paiement (et une facture)
     * par cours. Refusé si l'apprenant a déjà acheté l'un des cours, pour ne pas le lui facturer deux fois.
     */
    @Transactional
    public CheckoutResponse startCartCheckout(Long userId, CartCheckoutRequest request) {
        userService.forbidManagedAccount(userId, "Un compte élève ne peut pas acheter : crée un compte personnel pour acheter d'autres cours");
        List<Course> courses = new LinkedHashSet<>(request.courseIds()).stream().map(this::requirePurchasable).toList();
        for (Course course : courses) {
            if (hasSucceededPayment(userId, course.getId())) {
                throw new ApiException(HttpStatus.CONFLICT, "Vous avez déjà accès au cours « " + course.getTitle() + " »");
            }
        }
        return checkoutCourses(userId, courses, request.provider(), "/cart");
    }

    private Course requirePurchasable(Long courseId) {
        Course course = courseService.requireCourse(courseId);
        if (!course.isPublished()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Le cours « " + course.getTitle() + " » n'est pas publié");
        }
        if (course.getPrice().signum() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Le cours « " + course.getTitle() + " » est gratuit, inscrivez-vous directement");
        }
        return course;
    }

    private CheckoutResponse checkoutCourses(Long userId, List<Course> courses, PaymentProvider provider,
                                             String returnPath) {
        Instant now = Instant.now();
        PaymentGateway.CheckoutResult result = stripeGateway.startCheckout(userId,
                userService.getById(userId).email(),
                courses.stream()
                        .map(c -> new PaymentGateway.CheckoutItem(c.getId(), c.getTitle(), c.effectivePrice(now)))
                        .toList(),
                returnPath);
        for (int i = 0; i < courses.size(); i++) {
            Payment payment = new Payment();
            payment.setUserId(userId);
            payment.setCourseId(courses.get(i).getId());
            payment.setProvider(provider);
            payment.setProviderReference(result.providerReference());
            payment.setAmount(result.amounts().get(i));
            payment.setCurrency(result.currency());
            payment.setStatus(PaymentStatus.PENDING);
            paymentRepository.save(payment);
        }
        return new CheckoutResponse(result.checkoutUrl());
    }

    /** Démarre l'achat d'un pass d'abonnement (accès à tous les cours pendant {@code subscriptionDays} jours). */
    @Transactional
    public CheckoutResponse startSubscriptionCheckout(Long userId, CheckoutRequest request) {
        userService.forbidManagedAccount(userId, "Un compte élève ne peut pas acheter : crée un compte personnel pour acheter d'autres cours");
        UserDto user = userService.getById(userId);
        PaymentGateway.CheckoutResult result = stripeGateway
                .startCheckout(userId, user.email(), List.of(new PaymentGateway.CheckoutItem(null,
                        "Omnia — abonnement " + subscriptionDays + " jours", subscriptionPrice)), "/subscription");

        Payment payment = new Payment();
        payment.setUserId(userId);
        payment.setKind(PaymentKind.SUBSCRIPTION);
        payment.setProvider(request.provider());
        payment.setProviderReference(result.providerReference());
        payment.setAmount(result.amounts().get(0));
        payment.setCurrency(result.currency());
        payment.setStatus(PaymentStatus.PENDING);
        paymentRepository.save(payment);

        return new CheckoutResponse(result.checkoutUrl());
    }

    /**
     * Démarre le paiement d'une licence école par son gestionnaire ; la licence est créée par le module
     * {@code school} à la confirmation du paiement (voir {@link SchoolLicensePaidEvent}).
     */
    @Transactional
    public CheckoutResponse startSchoolLicenseCheckout(Long userId, SchoolLicenseCheckout request) {
        UserDto user = userService.getById(userId);
        // Un seul paiement ouvert par école : les sessions précédentes non payées sont annulées chez Stripe (elles ne
        // peuvent plus être payées) ; si l'une d'elles vient d'être payée, on n'en ouvre pas une deuxième.
        for (Payment pending : paymentRepository.findBySchoolIdAndKindAndStatus(request.schoolId(),
                PaymentKind.SCHOOL_LICENSE, PaymentStatus.PENDING)) {
            if (!stripeGateway.cancelCheckout(pending.getProviderReference())) {
                throw new ConflictException(
                        "Un paiement de licence vient d'être effectué pour cette école : la licence sera activée dans quelques instants");
            }
            pending.setStatus(PaymentStatus.FAILED);
        }
        PaymentGateway.CheckoutResult result = stripeGateway.startCheckout(userId, user.email(),
                List.of(new PaymentGateway.CheckoutItem(null, "Omnia — licence école " + request.schoolName()
                        + " (" + request.seats() + " places, " + request.days() + " jours)", request.price())),
                "/my-school");

        Payment payment = new Payment();
        payment.setUserId(userId);
        payment.setKind(PaymentKind.SCHOOL_LICENSE);
        payment.setSchoolId(request.schoolId());
        payment.setLicensePlanCode(request.planCode());
        payment.setLicenseSeats(request.seats());
        payment.setLicenseDays(request.days());
        payment.setBilledTo(request.schoolName());
        payment.setProvider(PaymentProvider.STRIPE);
        payment.setProviderReference(result.providerReference());
        payment.setAmount(result.amounts().get(0));
        payment.setCurrency(result.currency());
        payment.setStatus(PaymentStatus.PENDING);
        paymentRepository.save(payment);
        return new CheckoutResponse(result.checkoutUrl());
    }

    /** L'apprenant a un abonnement en cours (pass réussi dont l'accès n'est pas terminé). */
    @Transactional(readOnly = true)
    public boolean hasActiveSubscription(Long userId) {
        return paymentRepository.existsByUserIdAndKindAndStatusAndAccessUntilAfter(
                userId, PaymentKind.SUBSCRIPTION, PaymentStatus.SUCCEEDED, Instant.now());
    }

    /** Offre d'abonnement, avec l'état de l'abonnement de {@code userId} s'il est connecté. */
    @Transactional(readOnly = true)
    public SubscriptionDto subscription(Long userId) {
        Instant accessUntil = userId == null ? null : currentAccessUntil(userId);
        boolean active = accessUntil != null && accessUntil.isAfter(Instant.now());
        return new SubscriptionDto(subscriptionPrice, educaProperties.payment().stripe().currency().toUpperCase(),
                subscriptionDays, active, active ? accessUntil : null);
    }

    /**
     * Jeu de démo uniquement : enregistre un pass d'abonnement réussi (sans prestataire) si le compte n'a pas
     * d'abonnement en cours.
     */
    @Transactional
    public void recordDemoSubscription(Long userId) {
        if (hasActiveSubscription(userId)) {
            return;
        }
        Payment payment = new Payment();
        payment.setUserId(userId);
        payment.setKind(PaymentKind.SUBSCRIPTION);
        payment.setProvider(PaymentProvider.STRIPE);
        payment.setProviderReference("demo-subscription-" + userId + "-" + Instant.now().toEpochMilli());
        payment.setAmount(subscriptionPrice);
        payment.setCurrency("EUR");
        markSucceeded(payment);
    }

    /** Apprenants : exige un paiement réussi pour ce cours précis. Formateurs/admins : toujours autorisés. */
    @Transactional(readOnly = true)
    public boolean hasSucceededPayment(Long userId, Long courseId) {
        UserDto user = userService.getById(userId);
        if (user.roles().contains("INSTRUCTOR") || user.roles().contains("ADMIN")) {
            return true;
        }
        return paymentRepository.existsByUserIdAndCourseIdAndStatus(userId, courseId, PaymentStatus.SUCCEEDED);
    }

    /**
     * Jeu de démo uniquement : enregistre un achat réussi (sans passer par un prestataire) pour qu'un compte
     * de démo puisse suivre un cours payant. Idempotent.
     */
    @Transactional
    public void recordDemoPurchase(Long userId, Long courseId) {
        if (paymentRepository.existsByUserIdAndCourseIdAndStatus(userId, courseId, PaymentStatus.SUCCEEDED)) {
            return;
        }
        Course course = courseService.requireCourse(courseId);
        Payment payment = new Payment();
        payment.setUserId(userId);
        payment.setCourseId(courseId);
        payment.setProvider(PaymentProvider.STRIPE);
        payment.setProviderReference("demo-seed-" + userId + "-" + courseId);
        payment.setAmount(course.effectivePrice(Instant.now()));
        payment.setCurrency("EUR");
        markSucceeded(payment);
    }

    @Transactional(readOnly = true)
    public Page<AdminPaymentDto> registry(Pageable pageable) {
        return paymentRepository.findAllByOrderByCreatedAtDesc(pageable)
                .map(p -> new AdminPaymentDto(p.getId(), userService.displayNameById(p.getUserId()),
                        itemTitle(p), p.getKind(), p.getProvider(), p.getAmount(),
                        p.getCurrency(), p.getStatus(), p.getInvoiceNumber(), p.getCreatedAt()));
    }

    /** Chiffre d'affaires (paiements réussis) total et depuis {@code recentSince}, pour le tableau de bord admin. */
    @Transactional(readOnly = true)
    public RevenueStats revenueStats(java.time.Instant recentSince) {
        Object[] all = paymentRepository.totalsSince(PaymentStatus.SUCCEEDED, java.time.Instant.EPOCH).get(0);
        Object[] recent = paymentRepository.totalsSince(PaymentStatus.SUCCEEDED, recentSince).get(0);
        return new RevenueStats((BigDecimal) all[0], (Long) all[1], (BigDecimal) recent[0], (Long) recent[1],
                educaProperties.payment().stripe().currency());
    }

    public record RevenueStats(BigDecimal total, long sales, BigDecimal recent, long recentSales, String currency) {
    }

    /** Abonnés actifs (accès en cours) et montant total encaissé par les pass d'abonnement. */
    @Transactional(readOnly = true)
    public SubscriptionStats subscriptionStats() {
        Object[] row = paymentRepository.subscriptionTotals(Instant.now()).get(0);
        return new SubscriptionStats((Long) row[0], (BigDecimal) row[1]);
    }

    public record SubscriptionStats(long active, BigDecimal revenue) {
    }

    /**
     * Ventes des cours d'un formateur, de la plus récente à la plus ancienne : achats à l'unité, plus sa part des
     * pass d'abonnement. Un pass est partagé à parts égales entre les cours que l'abonné suit grâce à
     * l'abonnement et où il s'est inscrit avant la fin de ce pass (un cours suivi sur deux mois compte pour
     * les deux pass). Parts arrondies au centime inférieur : la somme ne dépasse jamais le prix du pass. S'y
     * ajoute la part des licences école (voir {@link SchoolLicenseShareProvider}).
     */
    @Transactional(readOnly = true)
    public List<InstructorSaleDto> instructorSales(Long instructorId) {
        List<Long> courseIds = courseService.courseIdsByInstructor(instructorId);
        if (courseIds.isEmpty()) {
            return List.of();
        }
        Map<Long, String> titles = new HashMap<>();
        List<InstructorSaleDto> sales = new ArrayList<>();
        for (Payment p : paymentRepository.findByCourseIdInAndStatusOrderByCreatedAtDesc(courseIds,
                PaymentStatus.SUCCEEDED)) {
            sales.add(new InstructorSaleDto(p.getId(), p.getCourseId(),
                    titles.computeIfAbsent(p.getCourseId(), id -> courseService.requireCourse(id).getTitle()),
                    userService.displayNameById(p.getUserId()), p.getAmount(), p.getCurrency(), p.getCreatedAt(),
                    PaymentKind.COURSE));
        }
        sales.addAll(subscriptionShares(Set.copyOf(courseIds), titles));
        for (SchoolLicenseShareProvider.LicenseShare share : schoolShares.sharesFor(Set.copyOf(courseIds))) {
            sales.add(new InstructorSaleDto(share.licenseId(), share.courseId(),
                    titles.computeIfAbsent(share.courseId(), id -> courseService.requireCourse(id).getTitle()),
                    share.schoolName(), share.amount(), share.currency(), share.date(), PaymentKind.SCHOOL_LICENSE));
        }
        sales.sort(Comparator.comparing(InstructorSaleDto::createdAt).reversed());
        return sales;
    }

    private List<InstructorSaleDto> subscriptionShares(Set<Long> courseIds, Map<Long, String> titles) {
        List<Payment> passes = paymentRepository.findByKindAndStatus(PaymentKind.SUBSCRIPTION, PaymentStatus.SUCCEEDED);
        if (passes.isEmpty()) {
            return List.of();
        }
        Map<Long, List<SubscriptionUsageProvider.SubscriptionUse>> usesByUser = subscriptionUsage
                .subscriptionUses(passes.stream().map(Payment::getUserId).collect(Collectors.toSet())).stream()
                .collect(Collectors.groupingBy(SubscriptionUsageProvider.SubscriptionUse::userId));
        List<InstructorSaleDto> shares = new ArrayList<>();
        for (Payment pass : passes) {
            List<Long> used = usesByUser.getOrDefault(pass.getUserId(), List.of()).stream()
                    .filter(u -> !u.enrolledAt().isAfter(pass.getAccessUntil()))
                    .map(SubscriptionUsageProvider.SubscriptionUse::courseId)
                    .toList();
            if (used.isEmpty()) {
                continue;
            }
            BigDecimal share = pass.getAmount().divide(BigDecimal.valueOf(used.size()), 2, RoundingMode.DOWN);
            for (Long courseId : used) {
                if (courseIds.contains(courseId)) {
                    shares.add(new InstructorSaleDto(pass.getId(), courseId,
                            titles.computeIfAbsent(courseId, id -> courseService.requireCourse(id).getTitle()),
                            userService.displayNameById(pass.getUserId()), share, pass.getCurrency(),
                            pass.getCreatedAt(), PaymentKind.SUBSCRIPTION));
                }
            }
        }
        return shares;
    }

    /** Factures de l'apprenant connecté : un paiement réussi = une facture. */
    @Transactional(readOnly = true)
    public List<InvoiceDto> myInvoices(Long userId) {
        return paymentRepository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, PaymentStatus.SUCCEEDED).stream()
                .map(p -> new InvoiceDto(p.getId(), p.getInvoiceNumber(), p.getCourseId(),
                        itemTitle(p), p.getKind(), p.getAccessUntil(), p.getProvider(), p.getAmount(),
                        p.getCurrency(), p.getStatus(), p.getCreatedAt()))
                .toList();
    }

    /**
     * PDF de facture généré à chaque téléchargement dans la langue demandée (sinon celle de l'acheteur), même
     * patron que CertificateService. Seuls les libellés changent d'une langue à l'autre : numéro, montant,
     * date et référence viennent de la base et restent identiques.
     */
    @Transactional(readOnly = true)
    public Resource downloadInvoice(Long paymentId, Long requesterId, boolean isAdmin, String lang) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement introuvable"));
        if (!isAdmin && !payment.getUserId().equals(requesterId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Cette facture ne vous appartient pas");
        }
        if (payment.getStatus() != PaymentStatus.SUCCEEDED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Aucune facture pour un paiement non abouti");
        }
        String resolvedLang = pdfDocuments.resolveLang(lang, userService.getById(payment.getUserId()).preferredLanguage());
        String buyerName = payment.getBilledTo() != null ? payment.getBilledTo()
                : userService.displayNameById(payment.getUserId());
        try {
            return new ByteArrayResource(renderInvoicePdf(payment, buyerName, resolvedLang));
        } catch (RuntimeException e) {
            log.error("Génération du PDF de la facture {} échouée", payment.getId(), e);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Facture indisponible");
        }
    }

    // ---------- webhooks ----------

    @Transactional
    public void handleStripeWebhook(String payload, String sigHeader) {
        if (!(stripeGateway instanceof StripePaymentGateway stripe)) {
            log.warn("Webhook Stripe reçu mais Stripe n'est pas configuré, ignoré");
            return;
        }
        StripePaymentGateway.StripeEventResult result = stripe.parseWebhook(payload, sigHeader);
        if ("checkout.session.completed".equals(result.type())) {
            confirmCheckout(PaymentProvider.STRIPE, result.checkoutSessionId());
        } else {
            log.debug("Évènement Stripe ignoré : {}", result.type());
        }
    }

    private void confirmCheckout(PaymentProvider provider, String providerReference) {
        List<Payment> payments = paymentRepository.findByProviderAndProviderReferenceOrderById(provider,
                providerReference);
        if (payments.isEmpty()) {
            log.warn("Webhook {} : référence {} introuvable localement, nouvelle tentative demandée",
                    provider, providerReference);
            throw new ApiException(HttpStatus.CONFLICT, "Paiement local pas encore visible, réessayer");
        }
        payments.stream().filter(p -> p.getStatus() != PaymentStatus.SUCCEEDED).forEach(this::markSucceeded);
    }

    // ---------- privé ----------

    /**
     * Confirme un paiement : statut, n° de facture et, pour un abonnement, fin d'accès prolongée de
     * {@code subscriptionDays} jours à partir de l'accès en cours (renouvellement anticipé) ou de maintenant.
     */
    private void markSucceeded(Payment payment) {
        if (payment.getKind() == PaymentKind.SUBSCRIPTION) {
            Instant now = Instant.now();
            Instant current = currentAccessUntil(payment.getUserId());
            Instant from = current != null && current.isAfter(now) ? current : now;
            payment.setAccessUntil(from.plus(subscriptionDays, java.time.temporal.ChronoUnit.DAYS));
        }
        payment.setStatus(PaymentStatus.SUCCEEDED);
        payment.setInvoiceNumber(nextInvoiceNumber());
        paymentRepository.save(payment);
        if (payment.getKind() == PaymentKind.SCHOOL_LICENSE) {
            events.publishEvent(new SchoolLicensePaidEvent(payment.getId(), payment.getSchoolId(),
                    payment.getLicensePlanCode(), payment.getLicenseSeats(), payment.getLicenseDays(),
                    payment.getAmount()));
        }
    }

    private Instant currentAccessUntil(Long userId) {
        return paymentRepository
                .findFirstByUserIdAndKindAndStatusOrderByAccessUntilDesc(userId, PaymentKind.SUBSCRIPTION, PaymentStatus.SUCCEEDED)
                .map(Payment::getAccessUntil)
                .orElse(null);
    }

    /** Libellé d'un paiement : titre du cours acheté, « Abonnement » pour un pass, nom de l'école pour une licence. */
    private String itemTitle(Payment payment) {
        return switch (payment.getKind()) {
            case SUBSCRIPTION -> "Abonnement";
            case SCHOOL_LICENSE -> payment.getBilledTo();
            case COURSE -> courseService.summary(payment.getCourseId()).title();
        };
    }

    /** Numérotation séquentielle par année, même patron que le n° de série des certificats. */
    private String nextInvoiceNumber() {
        return YearlySequence.next("INV", prefix -> paymentRepository
                .findFirstByInvoiceNumberStartingWithOrderByInvoiceNumberDesc(prefix)
                .map(Payment::getInvoiceNumber));
    }

    private byte[] renderInvoicePdf(Payment payment, String buyerName, String lang) {
        String description = switch (payment.getKind()) {
            case SUBSCRIPTION -> pdfDocuments.text("invoice.subscription", lang, String.valueOf(subscriptionDays),
                    pdfDocuments.dateTime(payment.getAccessUntil(), lang));
            case SCHOOL_LICENSE -> pdfDocuments.text("invoice.schoolLicense", lang,
                    PdfDocuments.escape(payment.getBilledTo()), String.valueOf(payment.getLicenseSeats()),
                    String.valueOf(payment.getLicenseDays()));
            case COURSE -> pdfDocuments.text("invoice.courseAccess", lang,
                    PdfDocuments.escape(courseService.summary(payment.getCourseId()).title()));
        };
        String html = """
                <html lang="%s"><head><meta charset="utf-8"/><style>
                  @page { size: A4; margin: 0; }
                  body { font-family: '%s'; color: #1f2937; margin: 48px; }
                  h1 { font-size: 24px; color: #2563eb; margin: 0 0 4px; }
                  .sub { color: #6b7280; margin: 0 0 32px; }
                  table { width: 100%%; border-collapse: collapse; margin-top: 16px; }
                  th, td { text-align: left; padding: 8px 0; border-bottom: 1px solid #e5e7eb; }
                  .total { font-weight: bold; font-size: 16px; }
                  .meta { margin-top: 32px; color: #6b7280; font-size: 12px; }
                  .parties { width: 100%%; margin-bottom: 24px; }
                  .parties td { border: none; vertical-align: top; width: 50%%; padding: 0; }
                  .label { color: #6b7280; font-size: 12px; text-transform: uppercase; }
                  .paid { color: #047857; font-weight: bold; }
                </style></head><body>
                <h1>%s</h1>
                <p class="sub">%s</p>
                <table class="parties"><tr>
                  <td><div class="label">%s</div><strong>Omnia</strong><br/>%s<br/>%s</td>
                  <td><div class="label">%s</div><strong>%s</strong></td>
                </tr></table>
                <table>
                  <tr><th>%s</th><th>%s</th><th>%s</th></tr>
                  <tr><td>%s</td><td>%s</td><td class="total">%s</td></tr>
                </table>
                <p>%s <span class="paid">%s</span></p>
                <p class="meta">%s</p>
                </body></html>
                """.formatted(lang, PdfDocuments.FONT_FAMILY,
                pdfDocuments.text("invoice.title", lang),
                pdfDocuments.text("invoice.meta", lang, payment.getInvoiceNumber(),
                        pdfDocuments.dateTime(payment.getCreatedAt(), lang)),
                pdfDocuments.text("invoice.seller", lang), pdfDocuments.text("invoice.platform", lang),
                PdfDocuments.escape(educaProperties.publicBaseUrl()),
                pdfDocuments.text("invoice.billedTo", lang), PdfDocuments.escape(buyerName),
                pdfDocuments.text("invoice.description", lang), pdfDocuments.text("invoice.paymentMethod", lang),
                pdfDocuments.text("invoice.amount", lang),
                description,
                pdfDocuments.text("invoice.provider." + payment.getProvider().name(), lang),
                formatAmount(payment.getAmount(), payment.getCurrency(), pdfDocuments.locale(lang)),
                pdfDocuments.text("invoice.status", lang),
                pdfDocuments.text("invoice.status." + payment.getStatus().name(), lang),
                pdfDocuments.text("invoice.reference", lang, PdfDocuments.escape(payment.getProviderReference())));

        return pdfDocuments.render(html);
    }

    /** « 19,99 € » (fr), « €19.99 » (en)… — espaces fines insécables (U+202F) ramenées à des insécables classiques. */
    static String formatAmount(BigDecimal amount, String currencyCode, Locale locale) {
        NumberFormat format = NumberFormat.getCurrencyInstance(locale);
        format.setCurrency(Currency.getInstance(currencyCode.toUpperCase(Locale.ROOT)));
        return format.format(amount).replace(' ', ' ');
    }
}
