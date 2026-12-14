package com.educa.backend.common;

import java.time.Year;
import java.util.Optional;
import java.util.function.Function;

/** Numéros séquentiels par année ({@code PREFIXE-2026-000042}) : factures, certificats. */
public final class YearlySequence {

    private YearlySequence() {
    }

    /**
     * Numéro qui suit le plus grand déjà attribué cette année. On ne compte pas les lignes existantes : après une
     * suppression, le compte retombe sur un numéro déjà pris.
     *
     * @param findLast renvoie le plus grand numéro commençant par le préfixe donné
     */
    public static String next(String prefix, Function<String, Optional<String>> findLast) {
        String start = prefix + "-" + Year.now().getValue() + "-";
        long last = findLast.apply(start)
                .map(number -> Long.parseLong(number.substring(start.length())))
                .orElse(0L);
        return start + String.format("%06d", last + 1);
    }
}
