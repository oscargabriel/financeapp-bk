package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.oscargabriel.financeapp.compartido.domain.model.SesionAbierta;
import com.oscargabriel.financeapp.compartido.domain.port.out.SesionDelTokenPort;
import com.oscargabriel.financeapp.compartido.support.TokenMother;

import reactor.core.publisher.Mono;

/**
 * El idioma de la description sale de la sesion del Bearer (FIN-189): el puerto va mockeado para
 * poder elegir el idioma guardado del usuario del token.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebExceptionHandlerIT {

    @Value("${local.server.port}")
    private int port;

    @MockitoBean
    private SesionDelTokenPort sesiones;

    private WebTestClient webTestClient;

    @BeforeEach
    void setUp() {
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10))
                .build();
        when(sesiones.sesionAbierta(any(), anyLong(), any())).thenReturn(abierta("es"));
    }

    @Test
    void devuelveElFormatoDeErrorEstandarEnUnaRutaInexistente() {
        webTestClient.get().uri("/api/no-existe")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.errors").isArray()
                .jsonPath("$.errors[0].code").isEqualTo("NOT_FOUND")
                .jsonPath("$.errors[0].description").isEqualTo("Recurso no encontrado")
                .jsonPath("$.errors[0].field").isEqualTo("request");
    }

    @Test
    void noFiltraInternalsEnElCuerpoDelError() {
        webTestClient.get().uri("/api/no-existe")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.trace").doesNotExist()
                .jsonPath("$.exception").doesNotExist()
                .jsonPath("$.path").doesNotExist();
    }

    /**
     * El codec corta el cuerpo antes de que exista un DTO. La suite no replica el 1 MB de
     * application.yaml, asi que aqui el limite es el de Spring por defecto (256 KB): basta con pasar
     * del MB para superar los dos.
     */
    @Test
    void devuelve413ConUnCodigoPropioCuandoElCuerpoSuperaElLimiteDelCodec() {
        webTestClient.post().uri("/api/accounts")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\": \"" + "x".repeat(1_100_000) + "\"}")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONTENT_TOO_LARGE)
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("PAYLOAD_TOO_LARGE")
                .jsonPath("$.errors[0].field").isEqualTo("body")
                .jsonPath("$.errors[0].description").isNotEmpty();
    }

    @Test
    void devuelve401SinCredencialesAntesDeLlegarAlHandler() {
        webTestClient.get().uri("/api/no-existe")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void conUnUsuarioEnInglesLaDescriptionSaleEnIngles() {
        when(sesiones.sesionAbierta(any(), anyLong(), any())).thenReturn(abierta("en"));

        webTestClient.get().uri("/api/no-existe")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("NOT_FOUND")
                .jsonPath("$.errors[0].description").isEqualTo("Resource not found")
                .jsonPath("$.errors[0].field").isEqualTo("request");
    }

    @Test
    void elIdiomaGuardadoGanaAAcceptLanguage() {
        when(sesiones.sesionAbierta(any(), anyLong(), any())).thenReturn(abierta("en"));

        webTestClient.get().uri("/api/no-existe")
                .headers(headers -> {
                    headers.setBearerAuth(TokenMother.valido());
                    headers.set(HttpHeaders.ACCEPT_LANGUAGE, "es");
                })
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.errors[0].description").isEqualTo("Resource not found");
    }

    @Test
    void conUnUsuarioEnEspanolAcceptLanguageEnNoCambiaNada() {
        webTestClient.get().uri("/api/no-existe")
                .headers(headers -> {
                    headers.setBearerAuth(TokenMother.valido());
                    headers.set(HttpHeaders.ACCEPT_LANGUAGE, "en");
                })
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.errors[0].description").isEqualTo("Recurso no encontrado");
    }

    @Test
    void elCambioDeIdiomaRigeDesdeLaPeticionSiguienteConElMismoToken() {
        when(sesiones.sesionAbierta(any(), anyLong(), any())).thenReturn(abierta("en"), abierta("es"));
        String token = TokenMother.valido();

        webTestClient.get().uri("/api/no-existe")
                .headers(headers -> headers.setBearerAuth(token))
                .exchange()
                .expectBody()
                .jsonPath("$.errors[0].description").isEqualTo("Resource not found");
        webTestClient.get().uri("/api/no-existe")
                .headers(headers -> headers.setBearerAuth(token))
                .exchange()
                .expectBody()
                .jsonPath("$.errors[0].description").isEqualTo("Recurso no encontrado");
    }

    @Test
    void unCuerpoQueNoEsJsonSaleConElTextoFijoSinElMotivoDelParser() {
        webTestClient.post().uri("/api/accounts")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("esto no es json")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("JSON_PARSING_ERROR")
                .jsonPath("$.errors[0].description").isEqualTo("Cuerpo de la peticion invalido")
                .jsonPath("$.errors[0].field").isEqualTo("body");
    }

    @Test
    void unCuerpoQueNoEsJsonSaleEnInglesParaUnUsuarioEnIngles() {
        when(sesiones.sesionAbierta(any(), anyLong(), any())).thenReturn(abierta("en"));

        webTestClient.post().uri("/api/accounts")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("esto no es json")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("JSON_PARSING_ERROR")
                .jsonPath("$.errors[0].description").isEqualTo("Invalid request body");
    }

    @Test
    void unCuerpoSinCamposAcumulaLosErroresEnInglesParaUnUsuarioEnIngles() {
        when(sesiones.sesionAbierta(any(), anyLong(), any())).thenReturn(abierta("en"));

        webTestClient.post().uri("/api/accounts")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(3)
                .jsonPath("$.errors[?(@.field == 'name')].code").isEqualTo(List.of("VALIDATION_ERROR"))
                .jsonPath("$.errors[?(@.field == 'name')].description").isEqualTo(List.of("Name is required"))
                .jsonPath("$.errors[?(@.field == 'type')].description").isEqualTo(List.of("Type is required"))
                .jsonPath("$.errors[?(@.field == 'currencyCode')].description")
                .isEqualTo(List.of("Currency is required"));
    }

    @Test
    void enElCuerpoSinCamposAcceptLanguageEsNoGanaAlIdiomaGuardado() {
        when(sesiones.sesionAbierta(any(), anyLong(), any())).thenReturn(abierta("en"));

        webTestClient.post().uri("/api/accounts")
                .headers(headers -> {
                    headers.setBearerAuth(TokenMother.valido());
                    headers.set(HttpHeaders.ACCEPT_LANGUAGE, "es");
                })
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[?(@.field == 'name')].description").isEqualTo(List.of("Name is required"));
    }

    @Test
    void lasReglasDeCamposDeCreditoSalenEnInglesParaUnUsuarioEnIngles() {
        when(sesiones.sesionAbierta(any(), anyLong(), any())).thenReturn(abierta("en"));

        webTestClient.post().uri("/api/accounts")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"name\": \"Billetera\", \"type\": \"CASH\", \"currencyCode\": \"COP\","
                        + " \"creditLimit\": 1000, \"statementDay\": 5}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[?(@.field == 'creditLimit')].description")
                .isEqualTo(List.of("Only a CREDIT account has a credit limit"))
                .jsonPath("$.errors[?(@.field == 'statementDay')].description")
                .isEqualTo(List.of("Only a CREDIT account has a statement day"));
    }

    @Test
    void lasReglasDeTransferenciaSalenEnInglesParaUnUsuarioEnIngles() {
        when(sesiones.sesionAbierta(any(), anyLong(), any())).thenReturn(abierta("en"));

        webTestClient.post().uri("/api/transactions")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("[{\"type\": \"TRANSFER\", \"accountId\": \"0192f8a0-0000-7000-8000-000000000001\","
                        + " \"amount\": 100, \"date\": \"2026-10-01\","
                        + " \"categoryId\": \"0192f8a0-0000-7000-8000-000000000002\"}]")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[?(@.field == '[0].destinationAccountId')].description")
                .isEqualTo(List.of("The destination account is required"))
                .jsonPath("$.errors[?(@.field == '[0].categoryId')].description")
                .isEqualTo(List.of("A transfer does not take a category"));
    }

    private static Mono<SesionAbierta> abierta(String idioma) {
        return Mono.just(new SesionAbierta(idioma, "America/Bogota", "COP"));
    }
}
