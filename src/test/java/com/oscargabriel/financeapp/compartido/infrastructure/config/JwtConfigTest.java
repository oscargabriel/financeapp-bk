package com.oscargabriel.financeapp.compartido.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

import com.oscargabriel.financeapp.compartido.domain.model.SesionAbierta;
import com.oscargabriel.financeapp.compartido.domain.port.out.SesionDelTokenPort;
import com.oscargabriel.financeapp.compartido.support.TokenMother;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class JwtConfigTest {

    private final JwtConfig config = new JwtConfig();

    private final SesionDelTokenPort sesiones = mock(SesionDelTokenPort.class);

    /**
     * HS256 no firma con menos de 256 bits. Fallar al construir el bean deja el contexto abajo en
     * el arranque, en vez de devolver 500 en el primer login de produccion.
     */
    @Test
    void noConstruyeLaClaveSiElSecretoEsDemasiadoCorto() {
        assertThatThrownBy(() -> config.jwtSigningKey("corto"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("spring.security.jwt.secret");
    }

    /** El mensaje se loguea al arrancar: no puede llevar el secreto dentro. */
    @Test
    void elMensajeDelSecretoCortoNoRepiteElSecreto() {
        assertThatThrownBy(() -> config.jwtSigningKey("clave-corta"))
                .hasMessageNotContaining("clave-corta");
    }

    @Test
    void aceptaUnSecretoDeExactamente32Bytes() {
        assertThatCode(() -> config.jwtSigningKey(TokenMother.SECRETO)).doesNotThrowAnyException();
        assertThat(config.jwtSigningKey(TokenMother.SECRETO).getAlgorithm()).isEqualTo("HS256");
    }

    @Test
    void elDecoderAceptaUnTokenPropioConLaSesionAbierta() {
        cuandoLaSesionEstaAbierta(Mono.just(abierta("es")));

        StepVerifier.create(decoder().decode(TokenMother.valido()))
                .assertNext(jwt -> assertThat(jwt.getSubject())
                        .isEqualTo(TokenMother.USUARIO.toString()))
                .verifyComplete();
    }

    @Test
    void elDecoderEntregaElIdiomaGuardadoDelUsuarioComoClaim() {
        cuandoLaSesionEstaAbierta(Mono.just(abierta("en")));

        StepVerifier.create(decoder().decode(TokenMother.valido()))
                .assertNext(jwt -> {
                    assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_IDIOMA)).isEqualTo("en");
                    assertThat(jwt.getSubject()).isEqualTo(TokenMother.USUARIO.toString());
                    assertThat(jwt.getClaims()).containsEntry(JwtConfig.CLAIM_VERSION_DE_SESION, 0L);
                    assertThat(jwt.getExpiresAt()).isNotNull();
                })
                .verifyComplete();
    }

    /** Un cliente no elige su idioma metiendolo en un token firmado: manda lo que dice la base. */
    @Test
    void elIdiomaDeLaBasePisaElClaimQueTraigaElToken() {
        cuandoLaSesionEstaAbierta(Mono.just(abierta("es")));

        StepVerifier.create(decoder().decode(TokenMother.conIdiomaPropio("en")))
                .assertNext(jwt -> assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_IDIOMA)).isEqualTo("es"))
                .verifyComplete();
    }

    /** FIN-292: la zona y la moneda base viajan en la misma lectura que el idioma. */
    @Test
    void elDecoderEntregaLaZonaYLaMonedaBaseDelUsuarioComoClaims() {
        cuandoLaSesionEstaAbierta(Mono.just(new SesionAbierta("es", "Europe/Madrid", "EUR")));

        StepVerifier.create(decoder().decode(TokenMother.valido()))
                .assertNext(jwt -> {
                    assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_ZONA)).isEqualTo("Europe/Madrid");
                    assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_MONEDA_BASE)).isEqualTo("EUR");
                    assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_IDIOMA)).isEqualTo("es");
                })
                .verifyComplete();
    }

    /** Un cliente no elige su zona ni su moneda metiendolas en un token firmado: manda la base. */
    @Test
    void laZonaYLaMonedaDeLaBasePisanLasQueTraigaElToken() {
        cuandoLaSesionEstaAbierta(Mono.just(new SesionAbierta("es", "America/Bogota", "COP")));

        StepVerifier.create(decoder().decode(TokenMother.conPreferenciasPropias("Asia/Tokyo", "JPY")))
                .assertNext(jwt -> {
                    assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_ZONA)).isEqualTo("America/Bogota");
                    assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_MONEDA_BASE)).isEqualTo("COP");
                })
                .verifyComplete();
    }

    /** El cambio de zona o de moneda base vale desde la peticion siguiente: nada se guarda entre tokens. */
    @Test
    void dosDecodificacionesSeguidasEntregaCadaUnaLoQueDijoElPuertoEnSuMomento() {
        when(sesiones.sesionAbierta(TokenMother.USUARIO, TokenMother.VERSION_DE_SESION, TokenMother.SESION))
                .thenReturn(Mono.just(new SesionAbierta("es", "America/Bogota", "COP")),
                        Mono.just(new SesionAbierta("es", "Europe/Madrid", "EUR")));
        ReactiveJwtDecoder decoder = decoder();

        StepVerifier.create(decoder.decode(TokenMother.valido()))
                .assertNext(jwt -> {
                    assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_ZONA)).isEqualTo("America/Bogota");
                    assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_MONEDA_BASE)).isEqualTo("COP");
                })
                .verifyComplete();
        StepVerifier.create(decoder.decode(TokenMother.valido()))
                .assertNext(jwt -> {
                    assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_ZONA)).isEqualTo("Europe/Madrid");
                    assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_MONEDA_BASE)).isEqualTo("EUR");
                })
                .verifyComplete();
    }

    @Test
    void elDecoderRechazaUnTokenExpirado() {
        StepVerifier.create(decoder().decode(TokenMother.expirado())).verifyError();
        verifyNoInteractions(sesiones);
    }

    @Test
    void elDecoderRechazaUnTokenFirmadoPorOtro() {
        StepVerifier.create(decoder().decode(TokenMother.conOtraFirma())).verifyError();
        verifyNoInteractions(sesiones);
    }

    /** Sin validar el emisor, un token firmado con la misma clave por otro servicio entraria. */
    @Test
    void elDecoderRechazaUnTokenDeOtroEmisor() {
        StepVerifier.create(decoder().decode(TokenMother.deOtroEmisor())).verifyError();
        verifyNoInteractions(sesiones);
    }

    /**
     * Cambio de contrasena, usuario desactivado o borrado: el puerto no distingue y el decoder
     * tampoco. Tiene que ser BadJwtException, la unica que el resource server convierte en 401;
     * cualquier otra JwtException sale como 500.
     */
    @Test
    void elDecoderRechazaUnTokenDeUnaSesionCerrada() {
        cuandoLaSesionEstaAbierta(Mono.empty());

        StepVerifier.create(decoder().decode(TokenMother.valido()))
                .verifyError(BadJwtException.class);
    }

    @Test
    void elDecoderRechazaUnTokenSinVersionDeSesionSinConsultarLaBase() {
        StepVerifier.create(decoder().decode(TokenMother.sinVersionDeSesion()))
                .verifyError(BadJwtException.class);
        verifyNoInteractions(sesiones);
    }

    /** FIN-286: un access de antes del cambio no dice a que sesion pertenece. */
    @Test
    void elDecoderRechazaUnTokenSinSesionSinConsultarLaBase() {
        StepVerifier.create(decoder().decode(TokenMother.sinSesion()))
                .verifyError(BadJwtException.class);
        verifyNoInteractions(sesiones);
    }

    @Test
    void elDecoderRechazaUnaSesionQueNoEsUuidSinConsultarLaBase() {
        StepVerifier.create(decoder().decode(TokenMother.conSesionQueNoEsUuid()))
                .verifyError(BadJwtException.class);
        verifyNoInteractions(sesiones);
    }

    @Test
    void elDecoderPreguntaPorElUsuarioLaVersionYLaSesionDelToken() {
        cuandoLaSesionEstaAbierta(Mono.just(abierta("es")));

        StepVerifier.create(decoder().decode(TokenMother.valido()))
                .assertNext(jwt -> assertThat(jwt.getClaimAsString(JwtConfig.CLAIM_SESION))
                        .isEqualTo(TokenMother.SESION.toString()))
                .verifyComplete();
    }

    /** Una sola sentencia por request Bearer: el decoder no consulta dos veces por el mismo token. */
    @Test
    void elDecoderConsultaElPuertoUnaSolaVezPorToken() {
        cuandoLaSesionEstaAbierta(Mono.just(abierta("es")));

        StepVerifier.create(decoder().decode(TokenMother.valido())).expectNextCount(1).verifyComplete();

        verify(sesiones, times(1)).sesionAbierta(any(), anyLong(), any());
        verifyNoMoreInteractions(sesiones);
    }

    @Test
    void elDecoderRechazaUnSujetoQueNoEsUuidSinConsultarLaBase() {
        StepVerifier.create(decoder().decode(TokenMother.conSujetoQueNoEsUuid()))
                .verifyError(BadJwtException.class);
        verifyNoInteractions(sesiones);
    }

    private void cuandoLaSesionEstaAbierta(Mono<SesionAbierta> respuesta) {
        when(sesiones.sesionAbierta(TokenMother.USUARIO, TokenMother.VERSION_DE_SESION, TokenMother.SESION))
                .thenReturn(respuesta);
    }

    private static SesionAbierta abierta(String idioma) {
        return new SesionAbierta(idioma, "America/Bogota", "COP");
    }

    private ReactiveJwtDecoder decoder() {
        SecretKey clave = config.jwtSigningKey(TokenMother.SECRETO);
        return config.jwtDecoder(clave, TokenMother.EMISOR, sesiones);
    }
}
