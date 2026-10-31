package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

class IdiomaDeLaPeticionTest {

    private final IdiomaDeLaPeticion idioma = new IdiomaDeLaPeticion();

    private static MockServerWebExchange peticion(String acceptLanguage) {
        MockServerHttpRequest.BaseBuilder<?> request = MockServerHttpRequest.get("/api/accounts");
        if (acceptLanguage != null) {
            request.header(HttpHeaders.ACCEPT_LANGUAGE, acceptLanguage);
        }
        return MockServerWebExchange.from(request);
    }

    @Test
    void elAtributoDelExchangeGanaALaCabecera() {
        MockServerWebExchange exchange = peticion("es");
        exchange.getAttributes().put(IdiomaDeLaPeticion.ATRIBUTO, "en");

        assertThat(idioma.resolveLocaleContext(exchange).getLocale()).isEqualTo(Locale.of("en"));
    }

    @Test
    void unAtributoQueNoEsUnIdiomaAdmitidoSeIgnora() {
        MockServerWebExchange exchange = peticion("en");
        exchange.getAttributes().put(IdiomaDeLaPeticion.ATRIBUTO, "fr");

        assertThat(idioma.resolveLocaleContext(exchange).getLocale()).isEqualTo(Locale.of("en"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "en-US,en;q=0.9,es;q=0.8 | en",
            "es-CO,es;q=0.9,en;q=0.8 | es",
            "fr-FR,fr;q=0.9,en;q=0.5 | en",
            "en;q=0.4,es;q=0.6       | es"
    })
    void sinAtributoEligeElPreferidoDeLaCabecera(String cabecera, String esperado) {
        assertThat(idioma.resolveLocaleContext(peticion(cabecera)).getLocale()).isEqualTo(Locale.of(esperado));
    }

    @Test
    void sinCabeceraEsEspanol() {
        assertThat(idioma.resolveLocaleContext(peticion(null)).getLocale()).isEqualTo(Locale.of("es"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"fr-FR", "*", ";;;", "en;q=abc", "  "})
    void unaCabeceraSinIdiomaAdmitidoOMalFormadaCaeEnEspanol(String cabecera) {
        assertThat(IdiomaDeLaPeticion.codigoDe(cabecera)).isEqualTo("es");
    }

    @Test
    void elIdiomaDeLaPeticionNoSeCambiaALaFuerza() {
        MockServerWebExchange exchange = peticion(null);

        assertThatThrownBy(() -> idioma.setLocaleContext(exchange, null))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
