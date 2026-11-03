package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.JwtMutator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.oscargabriel.financeapp.compartido.infrastructure.config.JwtConfig;
import com.oscargabriel.financeapp.compartido.infrastructure.config.SecurityConfig;
import com.oscargabriel.financeapp.compartido.support.SesionSiempreAbierta;
import com.oscargabriel.financeapp.core.domain.model.UpdatePreferencesCommand;
import com.oscargabriel.financeapp.core.domain.port.in.PreferencePort;
import com.oscargabriel.financeapp.core.support.UserMother;

import reactor.core.publisher.Mono;

/** Sin el base-path /api, igual que el resto de slices: la ruta completa la cubre PreferencesIT. */
@WebFluxTest(PreferenceController.class)
@Import({SecurityConfig.class, JwtConfig.class, SesionSiempreAbierta.class})
class PreferenceControllerTest {

    private static final String URI_PREFERENCIAS = "/users/me/preferences";

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private PreferencePort preferencias;

    private static JwtMutator tokenDelUsuario() {
        return mockJwt().jwt(jwt -> jwt.subject(UserMother.ID.toString()));
    }

    @Test
    void sinCredencialesEs401() {
        webTestClient.patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"language\": \"en\"}")
                .exchange()
                .expectStatus().isUnauthorized();

        verifyNoInteractions(preferencias);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"language\": null}", "{\"dateFormat\": null, \"baseCurrencyCode\": null}"})
    void unParcheVacioEs400EnBody(String cuerpo) {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("body");

        verifyNoInteractions(preferencias);
    }

    @Test
    void soloCamposDelPerfilEs400EnBody() {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"firstName\": \"Otro\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("body");

        verifyNoInteractions(preferencias);
    }

    @Test
    void unCampoDelPerfilJuntoAUnaPreferenciaSeIgnora() {
        when(preferencias.update(any(), any())).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfilConFormatos())));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"firstName\": \"Otro\", \"dateFormat\": \"iso\"}")
                .exchange()
                .expectStatus().isOk();

        verify(preferencias).update(UserMother.ID, new UpdatePreferencesCommand(null, "iso", null, null));
    }

    /** La moneda cuenta como preferencia (FIN-29): sola no es un parche vacio. */
    @Test
    void laMonedaBaseSolaLlegaAlCasoDeUso() {
        when(preferencias.update(any(), any())).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfil())));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"baseCurrencyCode\": \"USD\"}")
                .exchange()
                .expectStatus().isOk();

        verify(preferencias).update(UserMother.ID, new UpdatePreferencesCommand(null, null, null, "USD"));
    }

    @Test
    void elIdiomaSoloLlegaAlCasoDeUsoYElPatchLoDevuelve() {
        when(preferencias.update(any(), any())).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfilEnIngles())));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"language\": \"en\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.language").isEqualTo("en")
                .jsonPath("$.plan").isEqualTo("PAID");

        verify(preferencias).update(UserMother.ID, new UpdatePreferencesCommand("en", null, null, null));
    }

    @Test
    void unFormatoSoloLlegaAlCasoDeUsoYElPatchLoDevuelve() {
        when(preferencias.update(any(), any())).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfilConFormatos())));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"dateFormat\": \"ISO\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.dateFormat").isEqualTo("iso")
                .jsonPath("$.numberFormat").isEqualTo("comma-dot");

        verify(preferencias).update(UserMother.ID, new UpdatePreferencesCommand(null, "ISO", null, null));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"numberFormat\": \"comma-dot\"}")
                .exchange()
                .expectStatus().isOk();

        verify(preferencias).update(UserMother.ID, new UpdatePreferencesCommand(null, null, "comma-dot", null));
    }

    @Test
    void unFormatoDeFechaNoAdmitidoEsUn400EnDateFormatSinLlamarAlCasoDeUso() {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"language\": \"en\", \"dateFormat\": \"ymd\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("dateFormat");

        verifyNoInteractions(preferencias);
    }

    @Test
    void unFormatoDeNumerosNoAdmitidoEsUn400EnNumberFormatSinLlamarAlCasoDeUso() {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"language\": \"en\", \"numberFormat\": \"dot\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("numberFormat");

        verifyNoInteractions(preferencias);
    }

    @Test
    void unIdiomaNoAdmitidoEsUn400EnLanguageSinLlamarAlCasoDeUso() {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"language\": \"pt\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("language");

        verifyNoInteractions(preferencias);
    }

    @ParameterizedTest
    @ValueSource(strings = {"  ", "US", "U5D", "USDX"})
    void unaMonedaEnBlancoOMalFormadaEsUn400EnSuCampo(String moneda) {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PREFERENCIAS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"baseCurrencyCode\": \"" + moneda + "\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("baseCurrencyCode");

        verifyNoInteractions(preferencias);
    }
}
