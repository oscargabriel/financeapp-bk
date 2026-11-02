package com.oscargabriel.financeapp.compartido.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Locale;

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

    private static final LocalDate FECHA = LocalDate.of(2026, 11, 2);
    private static final Locale ES = Locale.forLanguageTag("es");
    private static final Locale EN = Locale.forLanguageTag("en");

    @Test
    void formatEscribeLaFechaSegunElCodigo() {
        assertThat(DateFormat.DMY.format(FECHA, ES)).isEqualTo("02/11/2026");
        assertThat(DateFormat.MDY.format(FECHA, ES)).isEqualTo("11/02/2026");
        assertThat(DateFormat.ISO.format(FECHA, ES)).isEqualTo("2026-11-02");
        assertThat(DateFormat.DMY_TEXT.format(FECHA, ES)).isEqualTo("02/nov/2026");
        assertThat(DateFormat.DMY_TEXT.format(FECHA, EN)).isEqualTo("02/Nov/2026");
    }

    @Test
    void formatNoDependeDelIdiomaSalvoEnElMesEnTexto() {
        assertThat(DateFormat.DMY.format(FECHA, EN)).isEqualTo("02/11/2026");
        assertThat(DateFormat.MDY.format(FECHA, EN)).isEqualTo("11/02/2026");
        assertThat(DateFormat.ISO.format(FECHA, EN)).isEqualTo("2026-11-02");
    }

    @Test
    void dmyTextNuncaLlevaPuntoEnLosDoceMeses() {
        for (Locale idioma : new Locale[] {ES, EN}) {
            for (int mes = 1; mes <= 12; mes++) {
                assertThat(DateFormat.DMY_TEXT.format(LocalDate.of(2026, mes, 5), idioma))
                        .doesNotContain(".")
                        .matches("05/\\p{L}+/2026");
            }
        }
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
