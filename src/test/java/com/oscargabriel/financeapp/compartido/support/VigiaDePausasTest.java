package com.oscargabriel.financeapp.compartido.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VigiaDePausasTest {

    @Test
    void anotarGuardaElMayorRetraso() {
        VigiaDePausas vigia = new VigiaDePausas();

        vigia.anotar(5_000_000L);
        vigia.anotar(9_000_000L);
        vigia.anotar(2_000_000L);

        assertThat(vigia.maximoMs()).isEqualTo(9L);
    }

    @Test
    void reiniciarVuelveElMaximoACero() {
        VigiaDePausas vigia = new VigiaDePausas();
        vigia.anotar(9_000_000L);

        vigia.reiniciar();

        assertThat(vigia.maximoMs()).isZero();
    }
}
