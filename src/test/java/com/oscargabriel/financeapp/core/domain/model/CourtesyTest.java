package com.oscargabriel.financeapp.core.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class CourtesyTest {

    private static final Instant AHORA = Instant.parse("2026-10-25T12:00:00Z");

    @Test
    void sinFinEstaVigente() {
        assertThat(new Courtesy(null).activeAt(AHORA)).isTrue();
    }

    @Test
    void conFinFuturoEstaVigente() {
        assertThat(new Courtesy(AHORA.plusSeconds(1)).activeAt(AHORA)).isTrue();
    }

    @Test
    void conFinPasadoNoEstaVigente() {
        assertThat(new Courtesy(AHORA.minusSeconds(1)).activeAt(AHORA)).isFalse();
    }

    @Test
    void conFinIgualAAhoraNoEstaVigentePorqueElInstanteEsExclusivo() {
        assertThat(new Courtesy(AHORA).activeAt(AHORA)).isFalse();
    }
}
