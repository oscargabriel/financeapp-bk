package com.oscargabriel.financeapp.core.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class StoredPlanTest {

    private static final Instant AHORA = Instant.parse("2026-10-26T12:00:00Z");

    @Test
    void gratisEsGratis() {
        assertThat(new StoredPlan(Plan.FREE, null).effectiveAt(AHORA)).isEqualTo(Plan.FREE);
    }

    @Test
    void cortesiaSinFinEsCortesia() {
        assertThat(new StoredPlan(Plan.COURTESY, null).effectiveAt(AHORA)).isEqualTo(Plan.COURTESY);
    }

    @Test
    void cortesiaConFinFuturoEsCortesia() {
        assertThat(new StoredPlan(Plan.COURTESY, AHORA.plusSeconds(1)).effectiveAt(AHORA)).isEqualTo(Plan.COURTESY);
    }

    @Test
    void pagoConFinFuturoEsPago() {
        assertThat(new StoredPlan(Plan.PAID, AHORA.plusSeconds(1)).effectiveAt(AHORA)).isEqualTo(Plan.PAID);
    }

    @Test
    void cortesiaVencidaEsGratis() {
        assertThat(new StoredPlan(Plan.COURTESY, AHORA.minusSeconds(1)).effectiveAt(AHORA)).isEqualTo(Plan.FREE);
    }

    @Test
    void pagoVencidoEsGratisYNoVuelveALaCortesia() {
        assertThat(new StoredPlan(Plan.PAID, AHORA.minusSeconds(1)).effectiveAt(AHORA)).isEqualTo(Plan.FREE);
    }

    @Test
    void conFinIgualAAhoraEsGratisPorqueElInstanteEsExclusivo() {
        assertThat(new StoredPlan(Plan.COURTESY, AHORA).effectiveAt(AHORA)).isEqualTo(Plan.FREE);
    }
}
