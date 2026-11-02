package com.oscargabriel.financeapp.compartido.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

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
    void forLanguageDaCommaDotEnInglesYDotCommaEnCualquierOtro() {
        assertThat(NumberFormat.forLanguage("en")).isEqualTo(NumberFormat.COMMA_DOT);
        assertThat(NumberFormat.forLanguage("es")).isEqualTo(NumberFormat.DOT_COMMA);
        assertThat(NumberFormat.forLanguage("pt")).isEqualTo(NumberFormat.DOT_COMMA);
    }

    @Test
    void formatSeparaMilesYDecimalesSegunElCodigo() {
        assertThat(NumberFormat.DOT_COMMA.format(new BigDecimal("45000.5"))).isEqualTo("45.000,5");
        assertThat(NumberFormat.COMMA_DOT.format(new BigDecimal("45000.5"))).isEqualTo("45,000.5");
        assertThat(NumberFormat.DOT_COMMA.format(new BigDecimal("1234567.89"))).isEqualTo("1.234.567,89");
        assertThat(NumberFormat.COMMA_DOT.format(new BigDecimal("1234567.89"))).isEqualTo("1,234,567.89");
    }

    @Test
    void formatRecortaACuatroDecimales() {
        assertThat(NumberFormat.DOT_COMMA.format(new BigDecimal("1.123456"))).isEqualTo("1,1235");
        assertThat(NumberFormat.COMMA_DOT.format(new BigDecimal("1.123456"))).isEqualTo("1.1235");
    }

    @Test
    void formatDaCeroYNegativos() {
        assertThat(NumberFormat.DOT_COMMA.format(BigDecimal.ZERO)).isEqualTo("0");
        assertThat(NumberFormat.COMMA_DOT.format(BigDecimal.ZERO)).isEqualTo("0");
        assertThat(NumberFormat.DOT_COMMA.format(new BigDecimal("-45000"))).isEqualTo("-45.000");
        assertThat(NumberFormat.COMMA_DOT.format(new BigDecimal("-45000"))).isEqualTo("-45,000");
    }

    @Test
    void decimalFormatAplicaElPatronConLosSimbolosDelFormato() {
        assertThat(NumberFormat.DOT_COMMA.decimalFormat("#,##0.##").format(new BigDecimal("1234567.891")))
                .isEqualTo("1.234.567,89");
        assertThat(NumberFormat.COMMA_DOT.decimalFormat("#,##0.##").format(new BigDecimal("1234567.891")))
                .isEqualTo("1,234,567.89");
        assertThat(NumberFormat.DOT_COMMA.decimalFormat("#,##0.0").format(new BigDecimal("100"))).isEqualTo("100,0");
        assertThat(NumberFormat.COMMA_DOT.decimalFormat("#,##0.0").format(new BigDecimal("100"))).isEqualTo("100.0");
        assertThat(NumberFormat.DOT_COMMA.decimalFormat("#,##0").format(new BigDecimal("1000"))).isEqualTo("1.000");
        assertThat(NumberFormat.COMMA_DOT.decimalFormat("#,##0").format(new BigDecimal("1000"))).isEqualTo("1,000");
    }

    @Test
    void decimalFormatDevuelveUnaInstanciaNuevaPorLlamada() {
        assertThat(NumberFormat.DOT_COMMA.decimalFormat("#,##0")).isNotSameAs(NumberFormat.DOT_COMMA.decimalFormat("#,##0"));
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
