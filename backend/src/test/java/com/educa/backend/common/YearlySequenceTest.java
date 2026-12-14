package com.educa.backend.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Year;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class YearlySequenceTest {

    private final String start = "INV-" + Year.now().getValue() + "-";

    @Test
    void commence_a_un_sans_numero_existant() {
        assertThat(YearlySequence.next("INV", prefix -> Optional.empty())).isEqualTo(start + "000001");
    }

    @Test
    void suit_le_plus_grand_numero_meme_si_des_lignes_ont_ete_supprimees() {
        assertThat(YearlySequence.next("INV", prefix -> Optional.of(prefix + "000052"))).isEqualTo(start + "000053");
    }
}
