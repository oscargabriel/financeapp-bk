package com.oscargabriel.financeapp.core.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

class NumberFormatTest {

    @Test
    void ofIgnoraLasMayusculas() {
        assertThat(NumberFormat.of("DOT-COMMA")).isEqualTo(NumberFormat.DOT_COMMA);
        assertThat(NumberFormat.of("Comma-Dot")).isEqualTo(NumberFormat.COMMA_DOT);
    }

    @Test
    void codeVaEnMinusculas() {
        assertThat(NumberFormat.DOT_COMMA.code()).isEqualTo("dot-comma");
        assertThat(NumberFormat.COMMA_DOT.code()).isEqualTo("comma-dot");
    }

    @Test
    void forLanguageDaCommaDotEnInglesYDotCommaEnEspanol() {
        assertThat(NumberFormat.forLanguage(Language.EN)).isEqualTo(NumberFormat.COMMA_DOT);
        assertThat(NumberFormat.forLanguage(Language.ES)).isEqualTo(NumberFormat.DOT_COMMA);
    }

    @Test
    void unValorDesconocidoLanzaArgumentoInvalido() {
        assertThatThrownBy(() -> NumberFormat.of("dot"))
                .isInstanceOfSatisfying(ArgumentoInvalidoException.class, e -> {
                    assertThat(e.clave()).isEqualTo("error.formato-numero.no-admitido");
                    assertThat(e.argumentos()).containsExactly("dot");
                });
    }
}
