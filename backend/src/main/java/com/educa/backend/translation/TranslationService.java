package com.educa.backend.translation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.annotation.PreDestroy;

/**
 * Traductions automatiques des contenus. Les modules décrivent leurs textes ({@link Item}) ; {@link #localize} renvoie
 * les traductions à jour dans la langue demandée et lance en arrière-plan celles qui manquent ou sont périmées
 * (texte d'origine modifié). La page affiche l'original en attendant : elle n'attend jamais DeepL.
 */
@Service
public class TranslationService {

    private static final Logger log = LoggerFactory.getLogger(TranslationService.class);

    /** Langues de l'interface (cibles des traductions). */
    public static final List<String> LANGUAGES = List.of("fr", "en", "de", "nl");

    private final MachineTranslationRepository repository;
    private final MachineTranslator translator;
    private final TransactionTemplate tx;
    /** Un seul fil : les traductions passent les unes après les autres, sans saturer DeepL. */
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "machine-translation");
        thread.setDaemon(true);
        return thread;
    });
    /** Traductions déjà demandées et pas encore enregistrées (évite de payer deux fois le même texte). */
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    public TranslationService(MachineTranslationRepository repository, MachineTranslator translator,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.translator = translator;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /**
     * Textes d'une entité à traduire.
     *
     * @param type       type d'entité (ex. {@code COURSE}, {@code CONTENT})
     * @param sourceLang langue d'origine des textes ; {@code null} si inconnue (DeepL la détecte)
     * @param fields     nom du champ → texte d'origine (les textes vides sont ignorés)
     */
    public record Item(String type, Long id, String sourceLang, Map<String, String> fields) {
    }

    public boolean enabled() {
        return translator.enabled();
    }

    /**
     * Traductions à jour dans {@code lang}, par type puis id puis champ. Un champ absent : pas (encore) de traduction,
     * afficher l'original. Sans effet si {@code lang} est vide ou est la langue d'origine.
     */
    @Transactional(readOnly = true)
    public Map<String, Map<Long, Map<String, String>>> localize(String lang, Collection<Item> items) {
        String target = normalize(lang);
        Map<String, Map<Long, Map<String, String>>> result = new HashMap<>();
        if (target == null || items.isEmpty()) {
            return result;
        }
        List<Item> relevant = items.stream().filter(item -> !target.equals(normalize(item.sourceLang()))).toList();
        Map<String, List<Item>> byType = relevant.stream().collect(Collectors.groupingBy(Item::type));
        List<Pending> missing = new ArrayList<>();
        for (Map.Entry<String, List<Item>> entry : byType.entrySet()) {
            Map<Long, Map<String, MachineTranslation>> stored = new HashMap<>();
            for (MachineTranslation row : repository.findByEntityTypeAndLangAndEntityIdIn(entry.getKey(), target,
                    entry.getValue().stream().map(Item::id).collect(Collectors.toSet()))) {
                stored.computeIfAbsent(row.getEntityId(), id -> new HashMap<>()).put(row.getField(), row);
            }
            for (Item item : entry.getValue()) {
                Map<String, MachineTranslation> rows = stored.getOrDefault(item.id(), Map.of());
                item.fields().forEach((field, text) -> {
                    if (text == null || text.isBlank()) {
                        return;
                    }
                    String hash = hash(text);
                    MachineTranslation row = rows.get(field);
                    if (row != null && row.getSourceHash().equals(hash)) {
                        result.computeIfAbsent(item.type(), t -> new HashMap<>())
                                .computeIfAbsent(item.id(), id -> new HashMap<>()).put(field, row.getText());
                    } else {
                        missing.add(new Pending(item.type(), item.id(), field, normalize(item.sourceLang()), target,
                                text, hash));
                    }
                });
            }
        }
        schedule(missing);
        return result;
    }

    /** Traduction trouvée par {@link #localize}, sinon {@code original}. */
    public static String pick(Map<String, Map<Long, Map<String, String>>> found, String type, Long id, String field,
            String original) {
        String value = found.getOrDefault(type, Map.of()).getOrDefault(id, Map.of()).get(field);
        return value != null ? value : original;
    }

    /** Textes d'un seul champ, de langue inconnue (avis, titres de profil…) : id → texte. */
    public static List<Item> items(String type, String field, Map<Long, String> texts) {
        return texts.entrySet().stream().filter(e -> e.getValue() != null && !e.getValue().isBlank())
                .map(e -> new Item(type, e.getKey(), null, Map.of(field, e.getValue()))).toList();
    }

    /** Fait traduire d'avance, dans toutes les langues de l'interface, les textes qui ne le sont pas encore. */
    @Transactional(readOnly = true)
    public void prefill(Collection<Item> items) {
        for (String lang : LANGUAGES) {
            localize(lang, items);
        }
    }

    /** Nombre de traductions en attente d'envoi à DeepL. */
    public int pending() {
        return inFlight.size();
    }

    public long stored() {
        return repository.count();
    }

    public java.util.Optional<MachineTranslator.Usage> usage() {
        return translator.usage();
    }

    // ---------- arrière-plan ----------

    private record Pending(String type, Long id, String field, String sourceLang, String targetLang, String text,
            String hash) {

        String key() {
            return type + ':' + id + ':' + field + ':' + targetLang + ':' + hash;
        }
    }

    private void schedule(List<Pending> pending) {
        if (!translator.enabled() || pending.isEmpty()) {
            return;
        }
        List<Pending> fresh = pending.stream().filter(p -> inFlight.add(p.key())).toList();
        if (fresh.isEmpty()) {
            return;
        }
        // Un appel DeepL par couple de langues
        Map<String, List<Pending>> byPair = fresh.stream()
                .collect(Collectors.groupingBy(p -> (p.sourceLang() == null ? "auto" : p.sourceLang()) + '>' + p.targetLang(), LinkedHashMap::new,
                        Collectors.toList()));
        byPair.values().forEach(group -> worker.submit(() -> translateGroup(group)));
    }

    private void translateGroup(List<Pending> group) {
        try {
            List<String> translated = translator.translate(group.stream().map(Pending::text).toList(),
                    group.get(0).sourceLang(), group.get(0).targetLang());
            tx.executeWithoutResult(status -> {
                for (int i = 0; i < group.size(); i++) {
                    save(group.get(i), translated.get(i));
                }
            });
            log.debug("{} texte(s) traduit(s) {} → {}", group.size(), group.get(0).sourceLang(),
                    group.get(0).targetLang());
        } catch (RuntimeException e) {
            // Quota épuisé, réseau… : l'original reste affiché, on réessaiera à la prochaine lecture
            log.warn("Traduction automatique échouée ({} texte(s) {} → {}) : {}", group.size(),
                    group.get(0).sourceLang(), group.get(0).targetLang(), e.getMessage());
        } finally {
            group.forEach(p -> inFlight.remove(p.key()));
        }
    }

    private void save(Pending p, String text) {
        MachineTranslation row = repository.findByEntityTypeAndEntityIdAndFieldAndLang(p.type(), p.id(), p.field(),
                p.targetLang()).orElseGet(MachineTranslation::new);
        row.setEntityType(p.type());
        row.setEntityId(p.id());
        row.setField(p.field());
        row.setLang(p.targetLang());
        row.setSourceHash(p.hash());
        row.setText(text);
        row.setUpdatedAt(Instant.now());
        repository.save(row);
    }

    @PreDestroy
    void shutdown() {
        worker.shutdownNow();
    }

    // ---------- outils ----------

    /** Code de langue de l'interface (fr, en, de, nl) ou {@code null} si inconnu. */
    static String normalize(String lang) {
        if (lang == null || lang.isBlank()) {
            return null;
        }
        String code = lang.trim().toLowerCase(Locale.ROOT);
        code = code.length() > 2 ? code.substring(0, 2) : code;
        return LANGUAGES.contains(code) ? code : null;
    }

    static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
