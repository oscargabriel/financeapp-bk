package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.BadCredentialsException;

import com.oscargabriel.financeapp.compartido.support.TextosReales;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import reactor.test.StepVerifier;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class UnauthenticatedEntryPointTest {

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    @Test
    void responde401ConCabeceraYCuerpoSerializado() {
        var entryPoint = new UnauthenticatedEntryPoint(JSON, TextosReales.puerto(), "Bearer");
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/accounts").build());

        StepVerifier.create(entryPoint.commence(exchange, new BadCredentialsException("token expirado")))
                .verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exchange.getResponse().getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
        assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE)).isEqualTo("Bearer");

        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(cuerpo -> {
                    JsonNode raiz = JSON.readTree(cuerpo);
                    assertThat(raiz.get("errors")).hasSize(1);
                    JsonNode error = raiz.get("errors").get(0);
                    assertThat(error.get("code").asString()).isEqualTo("UNAUTHENTICATED");
                    assertThat(error.get("description").asString()).isEqualTo("Autenticacion requerida");
                    assertThat(error.get("field").asString()).isEqualTo("authorization");
                    assertThat(cuerpo).doesNotContain("token expirado");
                })
                .verifyComplete();
    }

    @Test
    void siFallaLaSerializacionResponde401ConCuerpoDeRespaldoYLogueaElError() {
        ObjectMapper roto = mock(ObjectMapper.class);
        when(roto.writeValueAsString(any())).thenThrow(new IllegalStateException("serializador roto"));
        var entryPoint = new UnauthenticatedEntryPoint(roto, TextosReales.puerto(), "Basic");
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/auth/login").build());

        Logger logger = (Logger) LoggerFactory.getLogger(UnauthenticatedEntryPoint.class);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);

        try {
            StepVerifier.create(entryPoint.commence(exchange, new BadCredentialsException("credencial invalida")))
                    .verifyComplete();

            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(exchange.getResponse().getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
            assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE)).isEqualTo("Basic");

            StepVerifier.create(exchange.getResponse().getBodyAsString())
                    .assertNext(cuerpo -> {
                        JsonNode raiz = JSON.readTree(cuerpo);
                        assertThat(raiz.get("errors")).hasSize(1);
                        JsonNode error = raiz.get("errors").get(0);
                        assertThat(error.get("code").asString()).isEqualTo("UNAUTHENTICATED");
                        assertThat(error.get("description").asString()).isEqualTo("Authentication required");
                        assertThat(error.get("field").asString()).isEqualTo("authorization");
                    })
                    .verifyComplete();

            assertThat(logs.list)
                    .filteredOn(e -> e.getLevel() == Level.ERROR)
                    .singleElement()
                    .satisfies(e -> assertThat(e.getFormattedMessage())
                            .contains("Error serializando la respuesta 401"));
        } finally {
            logger.detachAppender(logs);
            logs.stop();
        }
    }
}
