package com.oscargabriel.financeapp.core.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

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
        assertThatThrownBy(() -> Language.of("fr"))
                .isInstanceOfSatisfying(ArgumentoInvalidoException.class, e -> {
                    assertThat(e.clave()).isEqualTo("error.idioma.no-admitido");
                    assertThat(e.argumentos()).containsExactly("fr");
                });
    }
}
