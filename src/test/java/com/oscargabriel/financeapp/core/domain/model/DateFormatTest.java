package com.oscargabriel.financeapp.core.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

class DateFormatTest {

    @Test
    void ofIgnoraLasMayusculas() {
        assertThat(DateFormat.of("DMY")).isEqualTo(DateFormat.DMY);
        assertThat(DateFormat.of("Mdy")).isEqualTo(DateFormat.MDY);
        assertThat(DateFormat.of("ISO")).isEqualTo(DateFormat.ISO);
        assertThat(DateFormat.of("Dmy-Text")).isEqualTo(DateFormat.DMY_TEXT);
    }

    @Test
    void codeVaEnMinusculas() {
        assertThat(DateFormat.DMY.code()).isEqualTo("dmy");
        assertThat(DateFormat.MDY.code()).isEqualTo("mdy");
        assertThat(DateFormat.ISO.code()).isEqualTo("iso");
        assertThat(DateFormat.DMY_TEXT.code()).isEqualTo("dmy-text");
    }

    @Test
    void unValorDesconocidoLanzaArgumentoInvalido() {
        assertThatThrownBy(() -> DateFormat.of("ymd"))
                .isInstanceOfSatisfying(ArgumentoInvalidoException.class, e -> {
                    assertThat(e.clave()).isEqualTo("error.formato-fecha.no-admitido");
                    assertThat(e.argumentos()).containsExactly("ymd");
                });
    }
}
