package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.web.reactive.function.server.RequestPredicates.GET;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.userdetails.ReactiveUserDetailsService;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

import com.oscargabriel.financeapp.compartido.domain.model.PreferenciasDeLaPeticion;
import com.oscargabriel.financeapp.compartido.domain.model.SesionAbierta;
import com.oscargabriel.financeapp.compartido.domain.port.out.SesionDelTokenPort;
import com.oscargabriel.financeapp.compartido.support.BasicMother;
import com.oscargabriel.financeapp.compartido.support.TokenMother;
import com.oscargabriel.financeapp.telegram.support.TelegramMother;

import reactor.core.publisher.Mono;

/**
 * Las dos cadenas de seguridad enteras contra un servidor real, que es el unico sitio donde se
 * ejercitan junto al base-path /api: las reglas se escriben sin ese prefijo porque lo quita el
 * HttpHandler antes, y un slice web no lo montaria.
 *
 * Desde FA-43 lo que se prueba no es solo que cada credencial sirva en su cadena, sino que la otra
 * no sirva: el securityMatcher es lo unico que separa las dos, y un matcher mal escrito dejaria
 * cualquiera de las dos credenciales entrando por las dos puertas.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class JwtSecurityIT {

    private static final String RUTA_PROTEGIDA = "/api/eco-del-token";

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private ApplicationContext contexto;

    private WebTestClient webTestClient;

    /**
     * Ruta de usar y tirar que devuelve el subject del token. Es la forma de comprobar que el
     * userId llega al controlador sin adelantar FA-15, que es la que va a consumirlo de verdad.
     */
    @TestConfiguration
    static class RutaDePrueba {

        @Bean
        RouterFunction<ServerResponse> ecoDelToken() {
            return route(GET("/eco-del-token"), request -> ReactiveSecurityContextHolder.getContext()
                    .map(contexto -> (Jwt) contexto.getAuthentication().getPrincipal())
                    .flatMap(jwt -> ServerResponse.ok().bodyValue(jwt.getSubject())));
        }

        /** Lo que un caso de uso veria de la peticion: zona y moneda leidas del contexto de Reactor. */
        @Bean
        RouterFunction<ServerResponse> ecoDePreferencias() {
            return route(GET("/eco-de-preferencias"), request -> PreferenciasDeLaPeticion.de(TokenMother.USUARIO)
                    .flatMap(preferencias -> ServerResponse.ok()
                            .bodyValue(preferencias.zona() + "|" + preferencias.monedaBase())));
        }
    }

    /** Reemplaza al adapter R2DBC: la suite no tiene base, y aqui hay que poder cerrar la sesion. */
    @MockitoBean
    private SesionDelTokenPort sesiones;

    @BeforeEach
    void setUp() {
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10))
                .build();
        when(sesiones.sesionAbierta(any(), anyLong(), any()))
                .thenReturn(Mono.just(new SesionAbierta("es", "America/Bogota", "COP")));
    }

    @Test
    void dejaPasarConUnTokenValidoYEntregaElUsuarioAlControlador() {
        webTestClient.get().uri(RUTA_PROTEGIDA)
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo(TokenMother.USUARIO.toString());
    }

    /** FIN-292: la zona y la moneda que respondio el puerto llegan a los casos de uso por el contexto. */
    @Test
    void laPeticionBearerLlevaLaZonaYLaMonedaQueRespondioElPuerto() {
        when(sesiones.sesionAbierta(any(), anyLong(), any()))
                .thenReturn(Mono.just(new SesionAbierta("es", "Europe/Madrid", "EUR")));

        webTestClient.get().uri("/api/eco-de-preferencias")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("Europe/Madrid|EUR");
    }

    @Test
    void devuelve401SinTokenConElFormatoDeErrorDelProyecto() {
        webTestClient.get().uri(RUTA_PROTEGIDA)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].description").isEqualTo("Autenticacion requerida")
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }

    /** FIN-189: sin un Bearer valido manda Accept-Language reducido a es/en, con es por defecto. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "en-US,en;q=0.9 | Authentication required",
            "en             | Authentication required",
            "es-CO,es;q=0.9 | Autenticacion requerida",
            "fr-FR          | Autenticacion requerida",
            ";;;            | Autenticacion requerida"
    })
    void elTextoDelRechazoSigueAcceptLanguage(String cabecera, String esperado) {
        webTestClient.get().uri(RUTA_PROTEGIDA)
                .header(HttpHeaders.ACCEPT_LANGUAGE, cabecera)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].description").isEqualTo(esperado)
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }

    /** Un token invalido no tiene dueno: no hay idioma guardado que leer, manda la cabecera. */
    @Test
    void unBearerMalFirmadoUsaAcceptLanguage() {
        webTestClient.get().uri(RUTA_PROTEGIDA)
                .headers(headers -> {
                    headers.setBearerAuth(TokenMother.conOtraFirma());
                    headers.set(HttpHeaders.ACCEPT_LANGUAGE, "en");
                })
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].description").isEqualTo("Authentication required");
    }

    /** Las rutas del Basic tampoco tienen sesion: el 401 de un Basic equivocado sigue la cabecera. */
    @Test
    void elRechazoDeUnBasicEquivocadoUsaAcceptLanguage() {
        webTestClient.post().uri("/api/auth/login")
                .headers(BasicMother.cabeceraConClaveIncorrecta())
                .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US,en;q=0.9")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{\"email\":\"\",\"password\":\"\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].description").isEqualTo("Authentication required");
    }

    @Test
    void devuelve401ConUnTokenExpirado() {
        esperaUn401Identico(TokenMother.expirado());
    }

    @Test
    void devuelve401ConUnTokenFirmadoPorOtro() {
        esperaUn401Identico(TokenMother.conOtraFirma());
    }

    /** Un token bien firmado pero de otra aplicacion que comparta la clave no entra aqui. */
    @Test
    void devuelve401ConUnTokenDeOtroEmisor() {
        esperaUn401Identico(TokenMother.deOtroEmisor());
    }

    @Test
    void devuelve401ConUnaCadenaQueNiSiquieraEsUnToken() {
        esperaUn401Identico("esto-no-es-un-jwt");
    }

    /**
     * FIN-47: el usuario cambio la contrasena o lo desactivaron despues de emitir el token. Firma,
     * emisor y vencimiento siguen bien; el 401 tiene que ser el mismo de siempre, y con su reto.
     */
    @Test
    void devuelve401ConUnTokenDeUnaSesionCerrada() {
        when(sesiones.sesionAbierta(TokenMother.USUARIO, TokenMother.VERSION_DE_SESION, TokenMother.SESION))
                .thenReturn(Mono.empty());

        esperaUn401Identico(TokenMother.valido());
        assertThat(retoCon(TokenMother.valido())).isEqualTo("Bearer");
    }

    /** Un access de antes de FIN-47 no trae la version de sesion: al desplegar, se vuelve al login. */
    @Test
    void devuelve401ConUnTokenSinVersionDeSesion() {
        esperaUn401Identico(TokenMother.sinVersionDeSesion());
    }

    /**
     * FIN-286: un access de antes del cambio trae la version de sesion pero no la sesion. Mismo 401,
     * con su reto, y sin llegar al puerto.
     */
    @Test
    void devuelve401ConUnTokenSinSesion() {
        esperaUn401Identico(TokenMother.sinSesion());
        assertThat(retoCon(TokenMother.sinSesion())).isEqualTo("Bearer");
        verify(sesiones, never()).sesionAbierta(any(), anyLong(), any());
    }

    /**
     * OWASP A05. El entry point de Spring publica el motivo en WWW-Authenticate como
     * error_description ("Jwt expired at ...", "Signed JWT rejected..."), que le dice a quien
     * prueba tokens exactamente cual de sus intentos se acerco mas.
     */
    @Test
    void elRechazoNoCuentaPorQueFalloElToken() {
        String cabecera = webTestClient.get().uri(RUTA_PROTEGIDA)
                .headers(headers -> headers.setBearerAuth(TokenMother.expirado()))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().exists(HttpHeaders.WWW_AUTHENTICATE)
                .returnResult(String.class)
                .getResponseHeaders()
                .getFirst(HttpHeaders.WWW_AUTHENTICATE);

        assertThat(cabecera).isEqualTo("Bearer");
        assertThat(cabecera).doesNotContain("error_description", "expired", "invalid_token");
    }

    @Test
    void elCuerpoDelRechazoTampocoLoCuenta() {
        byte[] cuerpo = webTestClient.get().uri(RUTA_PROTEGIDA)
                .headers(headers -> headers.setBearerAuth(TokenMother.conOtraFirma()))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().returnResult().getResponseBody();

        assertThat(new String(cuerpo))
                .doesNotContain("signature", "Signed JWT", "expired", "Jwt", "iss");
    }

    /** Desde FA-43 el alta tampoco es publica: sin la credencial compartida no se puede pedir. */
    @Test
    void elLoginNoEsAlcanzableSinCredenciales() {
        webTestClient.post().uri("/api/auth/login")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{\"email\":\"\",\"password\":\"\"}")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void elRegistroNoEsAlcanzableSinCredenciales() {
        webTestClient.post().uri("/api/auth/register")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    /**
     * Con el Basic llega al caso de uso y muere ahi por el payload vacio, no en el filtro: un 401
     * aqui querria decir que la credencial compartida no abre las rutas de auth.
     */
    @Test
    void elLoginEsAlcanzableConBasic() {
        webTestClient.post().uri("/api/auth/login")
                .headers(BasicMother.cabecera())
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{\"email\":\"\",\"password\":\"\"}")
                .exchange()
                .expectStatus().isBadRequest();
    }

    /** FIN-47: el refresco y el logout viven en la cadena del Basic, con el base-path delante. */
    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/refresh", "/api/auth/logout"})
    void elRefrescoYElLogoutSonAlcanzablesConBasic(String ruta) {
        webTestClient.post().uri(ruta)
                .headers(BasicMother.cabecera())
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].field").isEqualTo("refreshToken");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/refresh", "/api/auth/logout"})
    void elRefrescoYElLogoutNoAceptanUnTokenValido(String ruta) {
        String reto = webTestClient.post().uri(ruta)
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{\"refreshToken\":\"un-refresh\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .returnResult(String.class)
                .getResponseHeaders()
                .getFirst(HttpHeaders.WWW_AUTHENTICATE);

        assertThat(reto).isEqualTo("Basic");
    }

    /** FIN-52: el registro y el login con Google viven en la cadena del Basic, con el base-path delante. */
    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/google/register", "/api/auth/google/login"})
    void lasRutasDeGoogleSonAlcanzablesConBasic(String ruta) {
        webTestClient.post().uri(ruta)
                .headers(BasicMother.cabecera())
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].field").isEqualTo("idToken");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/google/register", "/api/auth/google/login"})
    void lasRutasDeGoogleNoAceptanUnTokenValido(String ruta) {
        String reto = webTestClient.post().uri(ruta)
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{\"idToken\":\"un-id-token\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .returnResult(String.class)
                .getResponseHeaders()
                .getFirst(HttpHeaders.WWW_AUTHENTICATE);

        assertThat(reto).isEqualTo("Basic");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/google/register", "/api/auth/google/login"})
    void lasRutasDeGoogleNoSonAlcanzablesSinCredenciales(String ruta) {
        webTestClient.post().uri(ruta)
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{\"idToken\":\"un-id-token\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Basic");
    }

    @Test
    void elRegistroEsAlcanzableConBasic() {
        webTestClient.post().uri("/api/auth/register")
                .headers(BasicMother.cabecera())
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isBadRequest();
    }

    /**
     * 503 y no 200 porque el R2DBC de la suite apunta a un puerto sin escucha: lo que este caso
     * prueba es que el Basic atraviesa la cadena, no el estado de la base. El 200 con la base
     * arriba solo lo ve bruno/system/status.yml, y el 200 con el puerto mockeado
     * StatusControllerTest.
     */
    @Test
    void elStatusEsAlcanzableConBasic() {
        webTestClient.get().uri("/api/status")
                .headers(BasicMother.cabecera())
                .exchange()
                .expectStatus().isEqualTo(503);
    }

    /** El usuario se compara igual que la clave: con la clave correcta y otro usuario, el mismo 401 y el mismo reto. */
    @Test
    void devuelve401ConElUsuarioBasicEquivocadoYLaClaveCorrecta() {
        webTestClient.get().uri("/api/status")
                .headers(BasicMother.cabeceraConUsuarioIncorrecto())
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Basic")
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].description").isEqualTo("Autenticacion requerida")
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }

    /**
     * La credencial Basic se compara en AutenticacionBasic, que no es un bean: ningun usuario en
     * memoria ni autenticador en el contexto, para que ninguna otra cadena los tome por defecto.
     */
    @Test
    void noHayUnUsuarioEnMemoriaQueAutentique() {
        assertThat(contexto.getBeanNamesForType(ReactiveUserDetailsService.class))
                .as("un ReactiveUserDetailsService seria el usuario por defecto de cualquier cadena "
                        + "que no declare su autenticador, y la credencial Basic dejaria de compararse "
                        + "solo en AutenticacionBasic")
                .isEmpty();
        assertThat(contexto.getBeanNamesForType(ReactiveAuthenticationManager.class))
                .as("un ReactiveAuthenticationManager seria el autenticador por defecto de cualquier "
                        + "cadena que no declare el suyo, y aceptaria credenciales fuera de la cadena "
                        + "que corresponde")
                .isEmpty();
    }

    /** El Bearer no sirve en la cadena del Basic, aunque el token sea impecable. */
    @Test
    void devuelve401EnElStatusConUnTokenValido() {
        webTestClient.get().uri("/api/status")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED");
    }

    /** Y el Basic no sirve en la cadena del JWT. */
    @Test
    void devuelve401EnUnaRutaDeApiConBasicValido() {
        webTestClient.get().uri(RUTA_PROTEGIDA)
                .headers(BasicMother.cabecera())
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED");
    }

    /**
     * FIN-89: el secreto del webhook de Telegram solo abre el webhook. Contra el status lo rechaza la
     * cadena del Basic y contra una ruta de la API la del JWT, cada una con su reto.
     */
    @Test
    void elSecretoDelWebhookNoAbreElStatus() {
        webTestClient.get().uri("/api/status")
                .headers(TelegramMother.cabecera())
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Basic")
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void elSecretoDelWebhookNoAbreUnaRutaDeLaApi() {
        webTestClient.get().uri("/api/accounts")
                .headers(TelegramMother.cabecera())
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void cualquierOtraRutaSigueCerrada() {
        webTestClient.get().uri("/api/status")
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.get().uri("/api/no-existe")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    /**
     * Cada cadena anuncia su propio esquema, y ninguna de las dos anuncia un realm: el nombre de
     * la aplicacion no tiene por que viajar en la cabecera de un rechazo.
     */
    @Test
    void cadaCadenaRetaConSuPropioEsquema() {
        assertThat(retoDe("/api/status")).isEqualTo("Basic");
        assertThat(retoDe(RUTA_PROTEGIDA)).isEqualTo("Bearer");

        String retoDelLogin = webTestClient.post().uri("/api/auth/login")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isUnauthorized()
                .returnResult(String.class)
                .getResponseHeaders()
                .getFirst(HttpHeaders.WWW_AUTHENTICATE);

        assertThat(retoDelLogin).isEqualTo("Basic");
    }

    @Test
    void lasTresCadenasIncluyenCspYReferrerPolicyYSinHstsEnHttpPlano() {
        esperarCabecerasDefensivasEnHttp(
                webTestClient.get().uri(RUTA_PROTEGIDA)
                        .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                        .exchange()
                        .expectStatus().isOk());
        esperarCabecerasDefensivasEnHttp(
                webTestClient.get().uri(RUTA_PROTEGIDA)
                        .exchange()
                        .expectStatus().isUnauthorized());

        esperarCabecerasDefensivasEnHttp(
                webTestClient.get().uri("/api/status")
                        .headers(BasicMother.cabecera())
                        .exchange()
                        .expectStatus().isEqualTo(503));
        esperarCabecerasDefensivasEnHttp(
                webTestClient.get().uri("/api/status")
                        .exchange()
                        .expectStatus().isUnauthorized());

        esperarCabecerasDefensivasEnHttp(
                webTestClient.post().uri("/api/telegram/webhook")
                        .header(HttpHeaders.CONTENT_TYPE, "application/json")
                        .bodyValue("{}")
                        .exchange()
                        .expectStatus().isUnauthorized());
    }

    @Test
    void lasTresCadenasIncluyenHstsEnPeticionesHttps() {
        WebTestClient httpsClient = WebTestClient.bindToApplicationContext(contexto)
                .configureClient()
                .baseUrl("https://api.example.com")
                .build();

        httpsClient.get().uri("/eco-del-token")
                .headers(headers -> headers.setBearerAuth(TokenMother.valido()))
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains");

        httpsClient.get().uri("/status")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Basic")
                .expectHeader().valueEquals("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains");

        httpsClient.post().uri("/telegram/webhook")
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Telegram")
                .expectHeader().valueEquals("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains");
    }

    private void esperarCabecerasDefensivasEnHttp(WebTestClient.ResponseSpec respuesta) {
        respuesta
                .expectHeader().valueEquals("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'")
                .expectHeader().valueEquals("Referrer-Policy", "no-referrer")
                .expectHeader().doesNotExist("Strict-Transport-Security");
    }

    private String retoDe(String ruta) {
        return webTestClient.get().uri(ruta)
                .exchange()
                .expectStatus().isUnauthorized()
                .returnResult(String.class)
                .getResponseHeaders()
                .getFirst(HttpHeaders.WWW_AUTHENTICATE);
    }

    private String retoCon(String token) {
        return webTestClient.get().uri(RUTA_PROTEGIDA)
                .headers(headers -> headers.setBearerAuth(token))
                .exchange()
                .expectStatus().isUnauthorized()
                .returnResult(String.class)
                .getResponseHeaders()
                .getFirst(HttpHeaders.WWW_AUTHENTICATE);
    }

    private void esperaUn401Identico(String token) {
        webTestClient.get().uri(RUTA_PROTEGIDA)
                .headers(headers -> headers.setBearerAuth(token))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.errors[0].description").isEqualTo("Autenticacion requerida")
                .jsonPath("$.errors[0].field").isEqualTo("authorization");
    }
}
