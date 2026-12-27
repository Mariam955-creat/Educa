package com.educa.backend.translation;

import java.util.List;
import java.util.Optional;

/** Pas de clé DeepL : aucune traduction automatique, l'original s'affiche. */
class DisabledTranslator implements MachineTranslator {

    @Override
    public boolean enabled() {
        return false;
    }

    @Override
    public List<String> translate(List<String> texts, String sourceLang, String targetLang) {
        throw new IllegalStateException("Traduction automatique non configurée");
    }

    @Override
    public Optional<Usage> usage() {
        return Optional.empty();
    }
}
