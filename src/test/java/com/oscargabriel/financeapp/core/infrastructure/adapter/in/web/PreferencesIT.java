package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.support.BasicMother;
import com.oscargabriel.financeapp.compartido.support.SesionSiempreAbierta;
import com.oscargabriel.financeapp.compartido.support.TokenMother;
import com.oscargabriel.financeapp.core.domain.model.UpdatePreferencesCommand;
import com.oscargabriel.financeapp.core.domain.port.in.PreferencePort;
import com.oscargabriel.financeapp.core.support.UserMother;

import reactor.core.publisher.Mono;

/**
 * Servidor real: la ruta de las preferencias queda bajo spring.webflux.base-path y en la cadena del JWT.
 * El camino con datos lo verifica bruno/users/ contra PostgreSQL, porque el R2DBC de la suite apunta a
 * un puerto sin escucha: por eso el caso de uso del parche es un mock.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(SesionSiempreAbierta.class)
class PreferencesIT {

    private static final String RUTA = "/api/users/me/preferences";

    @Value("${local.server.port}")
    private int port;

    @MockitoBean
    private PreferencePort preferencias;

    private WebTestClient webTestClient;

    @BeforeEach
    void setUp() {
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Test
    void sinCredencialesEsUn401ConElRetoDelJwt() {
        webTestClient.patch().uri(RUTA)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("WWW-Authenticate", "Bearer")
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }

    /** El Basic compartido abre /auth/* y /status, no las preferencias. */
    @Test
    void conElBasicCompartidoEsUn401() {
        webTestClient.patch().uri(RUTA)
                .headers(BasicMother.cabecera())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("WWW-Authenticate", "Bearer")
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void laMonedaSolaLlegaAlCasoDeUsoTalComoVino() {
        when(preferencias.update(any(), any())).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfil())));

        parcheDeMoneda()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.baseCurrencyCode").isEqualTo("COP");

        verify(preferencias).update(TokenMother.USUARIO, new UpdatePreferencesCommand(null, null, null, " eur "));
    }

    /** El 502 del caso de uso pasa por el WebExceptionHandler con la forma de error del proyecto. */
    @Test
    void laMonedaSinTasaSaleComo502EnServer() {
        when(preferencias.update(any(), any())).thenReturn(Mono.error(new DomainException(
                ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR,
                "No hay tasa de cambio para la moneda nueva; intenta de nuevo", "server")));

        parcheDeMoneda()
                .expectStatus().isEqualTo(HttpStatus.BAD_GATEWAY)
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("EXTERNAL_SERVICE_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("server");
    }

    private WebTestClient.ResponseSpec parcheDeMoneda() {
        return webTestClient.patch().uri(RUTA)
                .headers(cabeceras -> cabeceras.setBearerAuth(TokenMother.valido()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"baseCurrencyCode\": \" eur \"}")
                .exchange();
    }
}
