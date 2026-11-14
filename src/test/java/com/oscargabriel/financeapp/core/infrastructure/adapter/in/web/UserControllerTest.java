package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.JwtMutator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.core.domain.model.ChangePasswordCommand;
import com.oscargabriel.financeapp.core.domain.model.FirstPasswordCommand;
import com.oscargabriel.financeapp.core.domain.model.TelegramLink;
import com.oscargabriel.financeapp.core.domain.model.UpdateUserProfileCommand;
import com.oscargabriel.financeapp.core.domain.port.in.UserPort;
import com.oscargabriel.financeapp.compartido.infrastructure.config.JwtConfig;
import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.compartido.support.SesionSiempreAbierta;
import com.oscargabriel.financeapp.compartido.infrastructure.config.SecurityConfig;
import com.oscargabriel.financeapp.core.support.UserMother;

import reactor.core.publisher.Mono;

/** Sin el base-path /api, igual que el resto de slices: la ruta completa la cubre UsersIT. */
@WebFluxTest(UserController.class)
@Import({SecurityConfig.class, JwtConfig.class, SesionSiempreAbierta.class})
class UserControllerTest {

    private static final String URI_PERFIL = "/users/me";

    private static final String URI_CLAVE = "/users/me/password";

    private static final String URI_TELEGRAM = "/users/me/telegram";

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private UserPort usuarios;

    private static JwtMutator tokenDelUsuario() {
        return mockJwt().jwt(jwt -> jwt.subject(UserMother.ID.toString()));
    }

    @Test
    void devuelve401CuandoNoHayCredenciales() {
        webTestClient.get().uri(URI_PERFIL)
                .exchange()
                .expectStatus().isUnauthorized();

        verifyNoInteractions(usuarios);
    }

    @Test
    void devuelveElPerfilDelUsuarioDelTokenConElFormatoDelContrato() {
        when(usuarios.get(UserMother.ID)).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfil())));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_PERFIL)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(UserMother.ID.toString())
                .jsonPath("$.email").isEqualTo(UserMother.EMAIL)
                .jsonPath("$.firstName").isEqualTo("Ana")
                .jsonPath("$.lastName").isEqualTo(null)
                .jsonPath("$.phone").isEqualTo("+573001234567")
                .jsonPath("$.baseCurrencyCode").isEqualTo("COP")
                .jsonPath("$.timezone").isEqualTo("America/Bogota")
                .jsonPath("$.language").isEqualTo("es")
                .jsonPath("$.hasPassword").isEqualTo(true)
                .jsonPath("$.googleLinked").isEqualTo(false)
                .jsonPath("$.telegramLinked").isEqualTo(false)
                .jsonPath("$.plan").isEqualTo("PAID");
    }

    /** FIN-60: telegramLinked es un booleano; el id del chat no sale. */
    @Test
    void elPerfilTraeExactamenteLasClavesDelContrato() {
        when(usuarios.get(UserMother.ID)).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfilConTelegram())));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_PERFIL)
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<Map<String, Object>>() {
                })
                .value(cuerpo -> assertThat(cuerpo)
                        .containsOnlyKeys("id", "email", "firstName", "lastName", "phone", "baseCurrencyCode",
                                "timezone", "language", "dateFormat", "numberFormat", "hasPassword", "googleLinked",
                                "telegramLinked", "plan")
                        .containsEntry("telegramLinked", true));
    }

    /** FIN-233: los formatos van en minusculas y nunca en null. */
    @Test
    void elPerfilTraeLosFormatos() {
        when(usuarios.get(UserMother.ID)).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfilConFormatos())));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_PERFIL)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.dateFormat").isEqualTo("iso")
                .jsonPath("$.numberFormat").isEqualTo("comma-dot");
    }

    /** FIN-53: el front decide con estos dos campos si ofrece definir la primera contrasena. */
    @Test
    void elPerfilDeUnUsuarioDeGoogleDiceQueNoTieneContrasena() {
        when(usuarios.get(UserMother.ID)).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfilDeGoogle())));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_PERFIL)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.hasPassword").isEqualTo(false)
                .jsonPath("$.googleLinked").isEqualTo(true);
    }

    /** OWASP A02: el perfil nunca lleva la contrasena ni su hash, ni bajo otro nombre. */
    @Test
    void nuncaDevuelveLaContrasenaNiSuHash() {
        when(usuarios.get(UserMother.ID)).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfil())));

        byte[] cuerpo = webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_PERFIL)
                .exchange()
                .expectStatus().isOk()
                .expectBody().returnResult().getResponseBody();

        assertThat(new String(cuerpo)).doesNotContain("password").doesNotContain("Hash");
    }

    @Test
    void elPatchDevuelveElPerfilYTrasladaElParcheTalCual() {
        when(usuarios.update(any(), any())).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfil())));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PERFIL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"firstName": " Ana ", "lastName": "", "email": "Ana@Ejemplo.com", "phone": "+573001234567",
                         "timezone": "America/Bogota", "currentPassword": "unaClaveLarga"}
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(UserMother.ID.toString())
                .jsonPath("$.firstName").isEqualTo("Ana")
                .jsonPath("$.hasPassword").isEqualTo(true)
                .jsonPath("$.googleLinked").isEqualTo(false)
                .jsonPath("$.plan").isEqualTo("PAID");

        verify(usuarios).update(UserMother.ID, new UpdateUserProfileCommand(
                " Ana ", "", "Ana@Ejemplo.com", "+573001234567", "America/Bogota", "unaClaveLarga"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"firstName\": null}", "{\"currentPassword\": \"unaClaveLarga\"}"})
    void unParcheSinCamposModificablesEsUn400EnBody(String cuerpo) {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PERFIL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("body");

        verifyNoInteractions(usuarios);
    }

    /** La moneda, el idioma y los formatos ya no son del perfil (FIN-255): sin otro campo, el parche esta vacio. */
    @ParameterizedTest
    @ValueSource(strings = {
            "{\"baseCurrencyCode\": \"USD\"}",
            "{\"language\": \"en\"}",
            "{\"dateFormat\": \"iso\"}",
            "{\"numberFormat\": \"comma-dot\"}",
            "{\"language\": \"en\", \"dateFormat\": \"iso\", \"numberFormat\": \"comma-dot\", \"baseCurrencyCode\": \"USD\"}",
            "{\"language\": \"pt\", \"baseCurrencyCode\": \"US\"}"})
    void soloPreferenciasEs400EnBody(String cuerpo) {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PERFIL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("body");

        verifyNoInteractions(usuarios);
    }

    /** Ni se validan: un idioma o una moneda invalidos junto a un campo del perfil no rechazan el parche. */
    @ParameterizedTest
    @ValueSource(strings = {
            "{\"firstName\": \"Otro\", \"language\": \"en\", \"dateFormat\": \"iso\", \"numberFormat\": \"comma-dot\", \"baseCurrencyCode\": \"USD\"}",
            "{\"firstName\": \"Otro\", \"language\": \"pt\", \"dateFormat\": \"ymd\", \"numberFormat\": \"dot\", \"baseCurrencyCode\": \"US\"}"})
    void lasPreferenciasJuntoAUnCampoDelPerfilSeIgnoran(String cuerpo) {
        when(usuarios.update(any(), any())).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfil())));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PERFIL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .exchange()
                .expectStatus().isOk();

        verify(usuarios).update(UserMother.ID,
                new UpdateUserProfileCommand("Otro", null, null, null, null, null));
    }

    @Test
    void unNombreEnBlancoGanaALaMonedaIgnorada() {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PERFIL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"firstName\": \"  \", \"baseCurrencyCode\": \"US\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("firstName");

        verifyNoInteractions(usuarios);
    }

    /** El idioma que acompaña al celular no llega al comando: el aviso sale en el idioma ya guardado. */
    @Test
    void elIdiomaJuntoAlCelularNoLlegaAlComando() {
        when(usuarios.update(any(), any())).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfil())));

        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PERFIL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"phone\": \"+573001234567\", \"language\": \"en\"}")
                .exchange()
                .expectStatus().isOk();

        verify(usuarios).update(UserMother.ID,
                new UpdateUserProfileCommand(null, null, null, "+573001234567", null, null));
    }

    @Test
    void unCampoMalFormadoEsUn400SinLlamarAlCasoDeUso() {
        webTestClient.mutateWith(tokenDelUsuario()).patch().uri(URI_PERFIL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"phone\": \"12-34\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("phone");

        verifyNoInteractions(usuarios);
    }

    @Test
    void elPatchSinCredencialesEsUn401() {
        webTestClient.patch().uri(URI_PERFIL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"firstName\": \"Ana\"}")
                .exchange()
                .expectStatus().isUnauthorized();

        verifyNoInteractions(usuarios);
    }

    @Test
    void cambiarLaClaveEsUn204SinCuerpo() {
        when(usuarios.changePassword(any(), any())).thenReturn(Mono.empty());

        webTestClient.mutateWith(tokenDelUsuario()).put().uri(URI_CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"currentPassword\": \"unaClaveLarga\", \"newPassword\": \"otraClaveLarga\"}")
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();

        verify(usuarios).changePassword(UserMother.ID, new ChangePasswordCommand("unaClaveLarga", "otraClaveLarga"));
    }

    @Test
    void unaClaveNuevaCortaEsUn400SinLlamarAlCasoDeUso() {
        webTestClient.mutateWith(tokenDelUsuario()).put().uri(URI_CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"currentPassword\": \"unaClaveLarga\", \"newPassword\": \"corta12\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("newPassword");

        verifyNoInteractions(usuarios);
    }

    /** 400 y no 401: un 401 haria que el front cerrara una sesion que sigue siendo valida. */
    @Test
    void laClaveActualEquivocadaSaleComo400() {
        when(usuarios.changePassword(any(), any())).thenReturn(Mono.error(new DomainException(
                ErrorCategory.INVALID_INPUT, ErrorCodes.INVALID_CREDENTIALS, "La contrasena actual no es correcta",
                "currentPassword")));

        webTestClient.mutateWith(tokenDelUsuario()).put().uri(URI_CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"currentPassword\": \"noEsLaClave\", \"newPassword\": \"otraClaveLarga\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("INVALID_CREDENTIALS")
                .jsonPath("$.errors[0].field").isEqualTo("currentPassword");
    }

    @Test
    void cambiarLaClaveSinCredencialesEsUn401() {
        webTestClient.put().uri(URI_CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"currentPassword\": \"unaClaveLarga\", \"newPassword\": \"otraClaveLarga\"}")
                .exchange()
                .expectStatus().isUnauthorized();

        verifyNoInteractions(usuarios);
    }

    @Test
    void definirLaPrimeraClaveEsUn204SinCuerpo() {
        when(usuarios.setFirstPassword(any(), any())).thenReturn(Mono.empty());

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"idToken\": \"un.id-token.de-google\", \"newPassword\": \"primeraClaveLarga\"}")
                .exchange()
                .expectStatus().isNoContent()
                .expectBody().isEmpty();

        verify(usuarios).setFirstPassword(UserMother.ID,
                new FirstPasswordCommand("un.id-token.de-google", "primeraClaveLarga"));
    }

    @Test
    void definirLaPrimeraClaveSinCamposEsUn400EnCadaUno() {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[?(@.field == 'idToken')].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[?(@.field == 'newPassword')].code").isEqualTo("VALIDATION_ERROR");

        verifyNoInteractions(usuarios);
    }

    @ParameterizedTest
    @ValueSource(strings = {"corta12", "unaClaveDeMasDeSetentaYDosBytesUnaClaveDeMasDeSetentaYDosBytesUnaClaveDeMas"})
    void unaPrimeraClaveFueraDeLasReglasEsUn400(String clave) {
        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"idToken\": \"un.id-token.de-google\", \"newPassword\": \"" + clave + "\"}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("newPassword");

        verifyNoInteractions(usuarios);
    }

    /** Los errores del caso de uso salen con su status: 400 y no 401 para el token (decision 3 de FIN-53). */
    @ParameterizedTest
    @CsvSource({
        "INVALID_INPUT, BAD_REQUEST, INVALID_CREDENTIALS, idToken",
        "CONFLICT, CONFLICT, INVALID_STATE, newPassword",
        "UPSTREAM_FAILURE, BAD_GATEWAY, EXTERNAL_SERVICE_ERROR, idToken"
    })
    void losErroresDeLaPrimeraClaveSalenConSuStatus(ErrorCategory categoria, HttpStatus status, ErrorCodes codigo, String campo) {
        when(usuarios.setFirstPassword(any(), any())).thenReturn(Mono.error(
                new DomainException(categoria, codigo, "rechazado", campo)));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"idToken\": \"un.id-token.de-google\", \"newPassword\": \"primeraClaveLarga\"}")
                .exchange()
                .expectStatus().isEqualTo(status)
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo(codigo.getCode())
                .jsonPath("$.errors[0].field").isEqualTo(campo);
    }

    @Test
    void desvincularSinParametroNoBorraElCelular() {
        when(usuarios.unlinkTelegram(UserMother.ID, false)).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfil())));

        webTestClient.mutateWith(tokenDelUsuario()).delete().uri(URI_TELEGRAM)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.telegramLinked").isEqualTo(false)
                .jsonPath("$.phone").isEqualTo("+573001234567")
                .jsonPath("$.language").isEqualTo("es")
                .jsonPath("$.plan").isEqualTo("PAID");
    }

    @Test
    void desvincularTraeElIdiomaDelUsuario() {
        when(usuarios.unlinkTelegram(UserMother.ID, false))
                .thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfilEnIngles())));

        webTestClient.mutateWith(tokenDelUsuario()).delete().uri(URI_TELEGRAM)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.language").isEqualTo("en");
    }

    @Test
    void desvincularTraeLosFormatosDelUsuario() {
        when(usuarios.unlinkTelegram(UserMother.ID, false))
                .thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfilConFormatos())));

        webTestClient.mutateWith(tokenDelUsuario()).delete().uri(URI_TELEGRAM)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.dateFormat").isEqualTo("iso")
                .jsonPath("$.numberFormat").isEqualTo("comma-dot");
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "TRUE"})
    void desvincularConRemovePhoneTrueLoBorra(String valor) {
        when(usuarios.unlinkTelegram(UserMother.ID, true)).thenReturn(Mono.just(UserMother.conPlan(UserMother.unPerfil())));

        webTestClient.mutateWith(tokenDelUsuario()).delete().uri(URI_TELEGRAM + "?removePhone=" + valor)
                .exchange()
                .expectStatus().isOk();

        verify(usuarios).unlinkTelegram(UserMother.ID, true);
    }

    @ParameterizedTest
    @ValueSource(strings = {"si", "1", ""})
    void unRemovePhoneMalFormadoEsUn400EnSuCampo(String valor) {
        webTestClient.mutateWith(tokenDelUsuario()).delete().uri(URI_TELEGRAM + "?removePhone=" + valor)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors.length()").isEqualTo(1)
                .jsonPath("$.errors[0].code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.errors[0].field").isEqualTo("removePhone");

        verifyNoInteractions(usuarios);
    }

    @Test
    void pedirElEnlaceDeTelegramDevuelveLaUrlYElVencimiento() {
        when(usuarios.requestTelegramLink(UserMother.ID)).thenReturn(Mono.just(
                new TelegramLink("https://t.me/financeapp_bot?start=abc123", RelojFijo.AHORA)));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_TELEGRAM + "/link")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.url").isEqualTo("https://t.me/financeapp_bot?start=abc123")
                .jsonPath("$.expiresAt").isEqualTo("2026-10-01T00:00:00Z");
    }

    @Test
    void pedirElEnlaceSiendoGratisEsUn403EnPlan() {
        when(usuarios.requestTelegramLink(UserMother.ID)).thenReturn(Mono.error(
                new DomainException(ErrorCategory.FORBIDDEN, ErrorCodes.FULL_ACCESS_REQUIRED,
                        "error.acceso.total-requerido", "plan")));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_TELEGRAM + "/link")
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("FULL_ACCESS_REQUIRED")
                .jsonPath("$.errors[0].field").isEqualTo("plan");
    }

    @Test
    void pedirElEnlaceSinCelularAdmitidoEsUn409EnPhone() {
        when(usuarios.requestTelegramLink(UserMother.ID)).thenReturn(Mono.error(
                new DomainException(ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE,
                        "error.usuario.telegram-sin-celular-admitido", "phone")));

        webTestClient.mutateWith(tokenDelUsuario()).post().uri(URI_TELEGRAM + "/link")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CONFLICT)
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("INVALID_STATE")
                .jsonPath("$.errors[0].field").isEqualTo("phone");
    }

    @Test
    void pedirElEnlaceSinCredencialesEsUn401() {
        webTestClient.post().uri(URI_TELEGRAM + "/link")
                .exchange()
                .expectStatus().isUnauthorized();

        verifyNoInteractions(usuarios);
    }

    @Test
    void elUsuarioInactivoSaleComo401ConElFormatoDelProyecto() {
        when(usuarios.get(UserMother.ID)).thenReturn(Mono.error(new DomainException(
                ErrorCategory.UNAUTHENTICATED, ErrorCodes.UNAUTHENTICATED, "Autenticacion requerida", "authorization")));

        webTestClient.mutateWith(tokenDelUsuario()).get().uri(URI_PERFIL)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }
}
