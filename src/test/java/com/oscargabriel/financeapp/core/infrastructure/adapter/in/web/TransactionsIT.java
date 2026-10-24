package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.oscargabriel.financeapp.compartido.support.BasicMother;
import com.oscargabriel.financeapp.compartido.support.SesionSiempreAbierta;
import com.oscargabriel.financeapp.compartido.support.TokenMother;

/**
 * Servidor real: la ruta queda bajo spring.webflux.base-path y protegida por la cadena del JWT. El
 * alta con datos la verifica bruno/transactions/ contra PostgreSQL: el R2DBC de la suite apunta a un
 * puerto sin escucha.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(SesionSiempreAbierta.class)
class TransactionsIT {

    @Value("${local.server.port}")
    private int port;

    private WebTestClient webTestClient;

    @BeforeEach
    void setUp() {
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Test
    void devuelve401EnLaRutaConBasePathCuandoNoHayCredenciales() {
        webTestClient.post().uri("/api/transactions")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("[]")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("WWW-Authenticate", "Bearer");
    }

    @Test
    void noExponeElEndpointFueraDelBasePath() {
        webTestClient.post().uri("/transactions")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("[]")
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void rechazaElLoteVacioAntesDeConsultarLaBase() {
        webTestClient.post().uri("/api/transactions")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("[]")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("body");
    }

    /** Las partes se validan antes de consultar la base, cada error con el indice del elemento y el de la parte. */
    @Test
    void losErroresDeUnaParteLlevanElIndiceDelElementoYElDeLaParte() {
        webTestClient.post().uri("/api/transactions")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        [{"type": "EXPENSE", "accountId": "30000000-0000-7000-8000-000000000001",
                          "categoryId": "40000000-0000-7000-8000-000000000001", "amount": 50000,
                          "description": "Cena",
                          "shares": [{"affiliationId": "60000000-0000-7000-8000-000000000001", "amount": 100},
                                     {"affiliationId": "60000000-0000-7000-8000-000000000002", "amount": 0},
                                     null]}]
                        """)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(2)
                .jsonPath("$.errors[?(@.field == '[0].shares[1].amount')].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[?(@.field == '[0].shares[2]')].description").isEqualTo("La parte no puede ser nula");
    }

    private static final String MOVIMIENTO = "/api/transactions/50000000-0000-7000-8000-000000000001";

    @Test
    void elPatchSinCredencialesEsUn401ConElRetoDelJwt() {
        webTestClient.patch().uri(MOVIMIENTO)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"description\": \"Mercado\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("WWW-Authenticate", "Bearer")
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }

    @Test
    void elPatchConElBasicCompartidoEsUn401() {
        webTestClient.patch().uri(MOVIMIENTO)
                .headers(BasicMother.cabecera())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"description\": \"Mercado\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void elDeleteSinCredencialesEsUn401ConElRetoDelJwt() {
        webTestClient.delete().uri(MOVIMIENTO)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("WWW-Authenticate", "Bearer")
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }

    @Test
    void elDeleteConElBasicCompartidoEsUn401() {
        webTestClient.delete().uri(MOVIMIENTO)
                .headers(BasicMother.cabecera())
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED");
    }

    /** Pendientes, grupos (FIN-58) y los lotes (FIN-68, FIN-139) caen en la cadena del JWT, sin regla propia. */
    @ParameterizedTest
    @CsvSource({
            "GET,  /api/transactions/pending",
            "POST, /api/transactions/50000000-0000-7000-8000-000000000001/approve",
            "POST, /api/transactions/50000000-0000-7000-8000-000000000001/reject",
            "POST, /api/transactions/groups/71000000-0000-7000-8000-000000000001/approve",
            "POST, /api/transactions/groups/71000000-0000-7000-8000-000000000001/reject",
            "POST, /api/transactions/pending/reject",
            "POST, /api/transactions/pending/approve"})
    void losPendientesSinCredencialesSonUn401ConElRetoDelJwt(HttpMethod metodo, String ruta) {
        webTestClient.method(metodo).uri(ruta)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("WWW-Authenticate", "Bearer")
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }

    @ParameterizedTest
    @CsvSource({
            "GET,  /api/transactions/pending",
            "POST, /api/transactions/50000000-0000-7000-8000-000000000001/approve",
            "POST, /api/transactions/50000000-0000-7000-8000-000000000001/reject",
            "POST, /api/transactions/groups/71000000-0000-7000-8000-000000000001/approve",
            "POST, /api/transactions/groups/71000000-0000-7000-8000-000000000001/reject",
            "POST, /api/transactions/pending/reject",
            "POST, /api/transactions/pending/approve"})
    void losPendientesConElBasicCompartidoSonUn401(HttpMethod metodo, String ruta) {
        webTestClient.method(metodo).uri(ruta)
                .headers(BasicMother.cabecera())
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED");
    }

    /** Sin PATCH en la politica CORS, un navegador no llegaria a enviar la modificacion. */
    @Test
    void elPreflightDeUnPatchLoAutoriza() {
        webTestClient.options().uri(MOVIMIENTO)
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "PATCH")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().value("Access-Control-Allow-Methods",
                        metodos -> assertThat(metodos).contains("PATCH"));
    }

    @Test
    void elPreflightNoPermiteCredenciales() {
        webTestClient.options().uri(MOVIMIENTO)
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "PATCH")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "*")
                .expectHeader().doesNotExist("Access-Control-Allow-Credentials");
    }
}
