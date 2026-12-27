package com.educa.backend.translation;

import java.util.List;
import java.util.Optional;

/**
 * Prestataire de traduction automatique. Seule {@link DeepLTranslator} connaît l'API de DeepL ; repli
 * {@link DisabledTranslator} si la clé est absente (même patron que {@code AiAssistant}).
 */
public interface MachineTranslator {

    boolean enabled();

    /**
     * Traduit des textes (même ordre en sortie) de {@code sourceLang} vers {@code targetLang} (codes ISO à deux
     * lettres : fr, en, de, nl).
     */
    List<String> translate(List<String> texts, String sourceLang, String targetLang);

    /** Caractères consommés et limite du forfait sur la période en cours, si le prestataire les donne. */
    Optional<Usage> usage();

    record Usage(long characterCount, long characterLimit) {
    }
}
