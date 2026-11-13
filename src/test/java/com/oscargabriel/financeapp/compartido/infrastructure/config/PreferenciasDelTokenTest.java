package com.oscargabriel.financeapp.compartido.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;

import com.oscargabriel.financeapp.compartido.domain.model.PreferenciasDeLaPeticion;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class PreferenciasDelTokenTest {

    private static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");

    private final PreferenciasDelToken filtro = new PreferenciasDelToken();

    private final AtomicInteger llamadas = new AtomicInteger();

    private final AtomicReference<PreferenciasDeLaPeticion> vistas = new AtomicReference<>();

    private final WebFilterChain cadena = exchange -> Mono.defer(() -> {
        llamadas.incrementAndGet();
        return PreferenciasDeLaPeticion.de(USUARIO).doOnNext(vistas::set).then();
    });

    private static ServerWebExchange peticion() {
        return MockServerWebExchange.from(MockServerHttpRequest.method(HttpMethod.GET, "/api/algo"));
    }

    private static JwtAuthenticationToken tokenCon(String zona, String moneda) {
        Jwt.Builder jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject(USUARIO.toString())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60));
        if (zona != null) {
            jwt.claim(JwtConfig.CLAIM_ZONA, zona);
        }
        if (moneda != null) {
            jwt.claim(JwtConfig.CLAIM_MONEDA_BASE, moneda);
        }
        return new JwtAuthenticationToken(jwt.build());
    }

    private Mono<Void> filtrarCon(Authentication autenticacion) {
        return filtro.filter(peticion(), cadena)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(autenticacion));
    }

    @Test
    void elRestoDeLaCadenaVeLasPreferenciasDelTokenYCorreUnaSolaVez() {
        StepVerifier.create(filtrarCon(tokenCon("America/Bogota", "COP")))
                .verifyComplete();

        assertThat(llamadas.get()).isEqualTo(1);
        assertThat(vistas.get())
                .isEqualTo(new PreferenciasDeLaPeticion(USUARIO, ZoneId.of("America/Bogota"), "COP"));
    }

    @Test
    void sinAutenticacionJwtLaCadenaSigueUnaVezYSinPreferencias() {
        StepVerifier.create(filtrarCon(new UsernamePasswordAuthenticationToken("basic", "x")))
                .verifyComplete();

        assertThat(llamadas.get()).isEqualTo(1);
        assertThat(vistas.get()).isNull();
    }

    @Test
    void sinContextoDeSeguridadLaCadenaSigueUnaVezYSinPreferencias() {
        StepVerifier.create(filtro.filter(peticion(), cadena))
                .verifyComplete();

        assertThat(llamadas.get()).isEqualTo(1);
        assertThat(vistas.get()).isNull();
    }

    @Test
    void unaZonaQueElJdkNoReconoceSeTrataComoSinPreferenciasYNoFallaLaPeticion() {
        StepVerifier.create(filtrarCon(tokenCon("Marte/Olympus", "COP")))
                .verifyComplete();

        assertThat(llamadas.get()).isEqualTo(1);
        assertThat(vistas.get()).isNull();
    }

    @Test
    void unTokenSinZonaOSinMonedaNoDejaPreferenciasALaMitad() {
        StepVerifier.create(filtrarCon(tokenCon("America/Bogota", null)))
                .verifyComplete();

        assertThat(llamadas.get()).isEqualTo(1);
        assertThat(vistas.get()).isNull();
    }
}
