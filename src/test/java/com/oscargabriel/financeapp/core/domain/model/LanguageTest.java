package com.oscargabriel.financeapp.core.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class LanguageTest {

    @Test
    void ofIgnoraLasMayusculas() {
        assertThat(Language.of("EN")).isEqualTo(Language.EN);
        assertThat(Language.of("Es")).isEqualTo(Language.ES);
    }

    @Test
    void codeVaEnMinusculas() {
        assertThat(Language.ES.code()).isEqualTo("es");
        assertThat(Language.EN.code()).isEqualTo("en");
    }

    @Test
    void unValorDesconocidoLanzaIllegalArgument() {
        assertThatThrownBy(() -> Language.of("fr")).isInstanceOf(IllegalArgumentException.class);
    }
}
