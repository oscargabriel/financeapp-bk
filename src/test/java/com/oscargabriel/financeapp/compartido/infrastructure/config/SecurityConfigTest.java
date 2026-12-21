package com.oscargabriel.financeapp.compartido.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.cors.CorsConfiguration;

class SecurityConfigTest {

    @Test
    void conAsteriscoPermiteCualquierOrigenSinCredenciales() {
        CorsConfiguration politica = politicaCon("*");

        assertThat(politica.getAllowedOrigins()).containsExactly("*");
        assertThat(politica.getAllowCredentials()).isNotEqualTo(Boolean.TRUE);
        assertThat(politica.getExposedHeaders()).containsExactly("Retry-After");
    }

    @Test
    void conListaExplicitaPermiteSoloEsosOrigenesSinCredenciales() {
        CorsConfiguration politica = politicaCon("https://uno.example.com, https://dos.example.com");

        assertThat(politica.getAllowedOrigins())
                .isEqualTo(List.of("https://uno.example.com", "https://dos.example.com"));
        assertThat(politica.getAllowCredentials()).isNotEqualTo(Boolean.TRUE);
        assertThat(politica.getExposedHeaders()).containsExactly("Retry-After");
    }

    @Test
    void conEntradasVaciasOEnBlancoLasDescarta() {
        CorsConfiguration politica = politicaCon(" , https://uno.example.com, , https://dos.example.com, ");

        assertThat(politica.getAllowedOrigins())
                .isEqualTo(List.of("https://uno.example.com", "https://dos.example.com"));
        assertThat(politica.getAllowCredentials()).isNotEqualTo(Boolean.TRUE);
    }

    @Test
    void conSoloComasYEspaciosNoDejaOrigenesPermitidos() {
        CorsConfiguration politica = politicaCon(" , , ");

        assertThat(politica.getAllowedOrigins()).isNullOrEmpty();
        assertThat(politica.getAllowCredentials()).isNotEqualTo(Boolean.TRUE);
    }

    private CorsConfiguration politicaCon(String origenes) {
        return new SecurityConfig(origenes).corsConfigurationSource()
                .getCorsConfiguration(MockServerWebExchange.from(MockServerHttpRequest.get("/accounts")));
    }
}
