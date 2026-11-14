package com.oscargabriel.financeapp.compartido.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class Sha256Test {

    @Test
    void hexDaElVectorConocidoEnMinusculas() {
        assertThat(Sha256.hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void hexDaLoMismoEnDosLlamadas() {
        assertThat(Sha256.hex("token-de-prueba")).isEqualTo(Sha256.hex("token-de-prueba"));
    }
}
