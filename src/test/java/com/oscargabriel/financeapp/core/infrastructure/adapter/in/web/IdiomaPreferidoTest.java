package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.oscargabriel.financeapp.core.domain.model.Language;

class IdiomaPreferidoTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "en-US,en;q=0.9,es;q=0.8      | EN",
            "es-CO,es;q=0.9,en;q=0.8      | ES",
            "fr-FR,fr;q=0.9,en;q=0.5      | EN",
            "en;q=0.4,es;q=0.6            | ES",
            "EN-gb                        | EN"
    })
    void eligeElPreferidoEntreEspanolEIngles(String cabecera, Language esperado) {
        assertThat(IdiomaPreferido.de(cabecera)).isEqualTo(esperado);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"fr", "*", "en;q=abc", "  ", ";;;", "en;q=2"})
    void sinCabeceraSinCoincidenciaOMalFormadaEsEspanol(String cabecera) {
        assertThat(IdiomaPreferido.de(cabecera)).isEqualTo(Language.ES);
    }

    @Test
    void unaCabeceraSoloConIngles() {
        assertThat(IdiomaPreferido.de("en")).isEqualTo(Language.EN);
    }
}
