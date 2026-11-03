package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.oscargabriel.financeapp.compartido.support.Violaciones;
import com.oscargabriel.financeapp.core.domain.model.UpdatePreferencesCommand;

class UpdatePreferencesRequestTest {

    private static final String MENSAJE_IDIOMA = "El idioma debe ser es o en";

    private static final String MENSAJE_FECHA = "El formato de fecha debe ser dmy, mdy, iso o dmy-text";

    private static final String MENSAJE_FECHA_EN_BLANCO =
            "El formato de fecha no puede ir en blanco: para no cambiarlo, omitelo";

    private static final String MENSAJE_NUMERO = "El formato de numeros debe ser dot-comma o comma-dot";

    private static final String MENSAJE_NUMERO_EN_BLANCO =
            "El formato de numeros no puede ir en blanco: para no cambiarlo, omitelo";

    @Test
    void unParcheCompletoNoTieneViolaciones() {
        assertThat(Violaciones.de(new UpdatePreferencesRequest("en", "iso", "comma-dot", " usd "))).isEmpty();
    }

    @Test
    void todosLosCamposSonOpcionales() {
        assertThat(Violaciones.de(vacio())).isEmpty();
    }

    static Stream<Arguments> unCampoInvalido() {
        return Stream.of(
                Arguments.of("moneda en blanco", conMoneda("  "),
                        "baseCurrencyCode", "La moneda no puede ir en blanco: para no cambiarla, omitela"),
                Arguments.of("moneda de dos letras", conMoneda("US"),
                        "baseCurrencyCode", "La moneda debe ser un codigo de tres letras"),
                Arguments.of("moneda con un digito", conMoneda("U5D"),
                        "baseCurrencyCode", "La moneda debe ser un codigo de tres letras"),
                Arguments.of("idioma no admitido", conIdioma("fr"), "language", MENSAJE_IDIOMA),
                Arguments.of("idioma en blanco", conIdioma(""), "language",
                        "El idioma no puede ir en blanco: para no cambiarlo, omitelo"),
                Arguments.of("idioma de solo espacios", conIdioma("  "), "language",
                        "El idioma no puede ir en blanco: para no cambiarlo, omitelo"),
                Arguments.of("idioma con espacios", conIdioma(" en "), "language", MENSAJE_IDIOMA),
                Arguments.of("idioma de tres letras", conIdioma("eng"), "language", MENSAJE_IDIOMA),
                Arguments.of("formato de fecha no admitido", conFormatoDeFecha("ymd"), "dateFormat", MENSAJE_FECHA),
                Arguments.of("formato de fecha vacio", conFormatoDeFecha(""), "dateFormat", MENSAJE_FECHA_EN_BLANCO),
                Arguments.of("formato de fecha de solo espacios", conFormatoDeFecha("  "), "dateFormat",
                        MENSAJE_FECHA_EN_BLANCO),
                Arguments.of("formato de fecha con espacios", conFormatoDeFecha(" iso "), "dateFormat", MENSAJE_FECHA),
                Arguments.of("formato de numeros no admitido", conFormatoDeNumeros("dot"), "numberFormat",
                        MENSAJE_NUMERO),
                Arguments.of("formato de numeros vacio", conFormatoDeNumeros(""), "numberFormat",
                        MENSAJE_NUMERO_EN_BLANCO),
                Arguments.of("formato de numeros de solo espacios", conFormatoDeNumeros("  "), "numberFormat",
                        MENSAJE_NUMERO_EN_BLANCO),
                Arguments.of("formato de numeros con espacios", conFormatoDeNumeros(" comma-dot "), "numberFormat",
                        MENSAJE_NUMERO));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unCampoInvalido")
    void reportaUnSoloErrorEnElCampoInvalido(String caso, UpdatePreferencesRequest parche, String campo, String mensaje) {
        assertThat(Violaciones.de(parche)).containsExactly(Map.entry(campo, List.of(mensaje)));
    }

    @Test
    void elIdiomaAdmiteEsYEnEnCualquierCaja() {
        assertThat(Violaciones.de(conIdioma("EN"))).isEmpty();
        assertThat(Violaciones.de(conIdioma("es"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"dmy", "mdy", "iso", "dmy-text", "ISO", "Dmy-Text"})
    void elFormatoDeFechaAdmiteElCatalogoEnCualquierCaja(String valor) {
        assertThat(Violaciones.de(conFormatoDeFecha(valor))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"dot-comma", "comma-dot", "COMMA-DOT", "Dot-Comma"})
    void elFormatoDeNumerosAdmiteElCatalogoEnCualquierCaja(String valor) {
        assertThat(Violaciones.de(conFormatoDeNumeros(valor))).isEmpty();
    }

    @Test
    void unParcheSinCamposNoCambiaNada() {
        assertThat(vacio().sinCambios()).isTrue();
    }

    @Test
    void cualquierPreferenciaCuentaComoCambio() {
        assertThat(conIdioma("en").sinCambios()).isFalse();
        assertThat(conFormatoDeFecha("iso").sinCambios()).isFalse();
        assertThat(conFormatoDeNumeros("comma-dot").sinCambios()).isFalse();
        assertThat(conMoneda("USD").sinCambios()).isFalse();
    }

    @Test
    void elComandoLlevaLosCuatroCamposTalComoLlegaron() {
        assertThat(new UpdatePreferencesRequest("en", "iso", "comma-dot", " usd ").toCommand())
                .isEqualTo(new UpdatePreferencesCommand("en", "iso", "comma-dot", " usd "));
    }

    private static UpdatePreferencesRequest vacio() {
        return new UpdatePreferencesRequest(null, null, null, null);
    }

    private static UpdatePreferencesRequest conIdioma(String idioma) {
        return new UpdatePreferencesRequest(idioma, null, null, null);
    }

    private static UpdatePreferencesRequest conFormatoDeFecha(String formato) {
        return new UpdatePreferencesRequest(null, formato, null, null);
    }

    private static UpdatePreferencesRequest conFormatoDeNumeros(String formato) {
        return new UpdatePreferencesRequest(null, null, formato, null);
    }

    private static UpdatePreferencesRequest conMoneda(String moneda) {
        return new UpdatePreferencesRequest(null, null, null, moneda);
    }
}
