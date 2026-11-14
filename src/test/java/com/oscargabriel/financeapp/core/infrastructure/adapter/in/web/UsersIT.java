package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import java.time.Duration;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.oscargabriel.financeapp.compartido.support.BasicMother;
import com.oscargabriel.financeapp.compartido.support.SesionSiempreAbierta;
import com.oscargabriel.financeapp.core.domain.port.in.UserPort;

/**
 * Servidor real: las cuatro rutas del perfil quedan bajo spring.webflux.base-path y en la cadena del
 * JWT. El camino con datos lo verifica bruno/users/ contra PostgreSQL, porque el R2DBC de la suite
 * apunta a un puerto sin escucha: por eso el caso de uso del parche es un mock.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(SesionSiempreAbierta.class)
class UsersIT {

    @Value("${local.server.port}")
    private int port;

    @MockitoBean
    private UserPort usuarios;

    private WebTestClient webTestClient;

    @BeforeEach
    void setUp() {
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10))
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET /api/users/me", "PATCH /api/users/me", "PUT /api/users/me/password",
        "POST /api/users/me/password", "DELETE /api/users/me/telegram", "POST /api/users/me/telegram/link"})
    void sinCredencialesEsUn401ConElRetoDelJwt(String ruta) {
        pedir(ruta, cabeceras -> { })
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("WWW-Authenticate", "Bearer")
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }

    /** El Basic compartido abre /auth/* y /status, no el perfil. */
    @ParameterizedTest
    @ValueSource(strings = {"GET /api/users/me", "PATCH /api/users/me", "PUT /api/users/me/password",
        "POST /api/users/me/password", "DELETE /api/users/me/telegram", "POST /api/users/me/telegram/link"})
    void conElBasicCompartidoEsUn401(String ruta) {
        pedir(ruta, BasicMother.cabecera())
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("WWW-Authenticate", "Bearer")
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }

    private WebTestClient.ResponseSpec pedir(String ruta, Consumer<HttpHeaders> cabeceras) {
        String[] partes = ruta.split(" ");
        return webTestClient.method(HttpMethod.valueOf(partes[0])).uri(partes[1])
                .headers(cabeceras)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange();
    }
}
