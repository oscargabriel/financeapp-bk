package com.oscargabriel.financeapp.core.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PlanTest {

    @Test
    void gratisNoDaAccesoTotal() {
        assertThat(Plan.FREE.daAccesoTotal()).isFalse();
    }

    @Test
    void cortesiaDaAccesoTotal() {
        assertThat(Plan.COURTESY.daAccesoTotal()).isTrue();
    }

    @Test
    void pagoDaAccesoTotal() {
        assertThat(Plan.PAID.daAccesoTotal()).isTrue();
    }
}
