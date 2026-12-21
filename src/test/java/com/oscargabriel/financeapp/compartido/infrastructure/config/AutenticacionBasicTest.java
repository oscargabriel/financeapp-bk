package com.oscargabriel.financeapp.compartido.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import com.oscargabriel.financeapp.compartido.support.BasicMother;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * La credencial compartida de la cadena Basic se compara en tiempo constante, sin usuario en memoria
 * ni BCrypt. Los mensajes de error no llevan ni lo recibido ni lo esperado: el entry point los
 * pasa al log.
 */
class AutenticacionBasicTest {

    private final ReactiveAuthenticationManager autenticador =
            AutenticacionBasic.autenticador(BasicMother.USUARIO, BasicMother.CLAVE, false);

    private static Authentication pide(String usuario, String clave) {
        return UsernamePasswordAuthenticationToken.unauthenticated(usuario, clave);
    }

    @Test
    void autenticaConElUsuarioYLaClaveCorrectos() {
        StepVerifier.create(autenticador.authenticate(pide(BasicMother.USUARIO, BasicMother.CLAVE)))
                .assertNext(autenticacion -> {
                    assertThat(autenticacion.isAuthenticated()).isTrue();
                    assertThat(autenticacion.getPrincipal()).isEqualTo(BasicMother.USUARIO);
                    assertThat(autenticacion.getCredentials()).isNull();
                    assertThat(autenticacion.getAuthorities()).extracting("authority")
                            .containsExactly("ROLE_SERVICE");
                })
                .verifyComplete();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "monitor-de-pruebas | clave-incorrecta",
            "otro-usuario       | clave-basic-de-pruebas",
            "otro-usuario       | clave-incorrecta",
            "monitor            | clave-basic-de-pruebas",
            "monitor-de-pruebas-y-mas | clave-basic-de-pruebas",
            "monitor-de-pruebas | clave-basic",
            "monitor-de-pruebas | clave-basic-de-pruebas-y-mas"
    })
    void rechazaCualquierParQueNoSeaElConfigurado(String usuario, String clave) {
        StepVerifier.create(autenticador.authenticate(pide(usuario, clave)))
                .verifyErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(BadCredentialsException.class);
                    assertThat(error.getMessage())
                            .doesNotContain(usuario.trim(), clave.trim(), BasicMother.USUARIO, BasicMother.CLAVE);
                });
    }

    @Test
    void rechazaValoresVacios() {
        StepVerifier.create(autenticador.authenticate(pide("", "")))
                .verifyError(BadCredentialsException.class);
        StepVerifier.create(autenticador.authenticate(pide(BasicMother.USUARIO, "")))
                .verifyError(BadCredentialsException.class);
        StepVerifier.create(autenticador.authenticate(pide("", BasicMother.CLAVE)))
                .verifyError(BadCredentialsException.class);
    }

    @Test
    void elMensajeDelRechazoEsElMismoSeaCualSeaElCampoQueFallo() {
        StepVerifier.create(Mono.zip(
                        mensajeDe(pide(BasicMother.USUARIO, "mala")),
                        mensajeDe(pide("malo", BasicMother.CLAVE))))
                .assertNext(par -> assertThat(par.getT1()).isNotBlank().isEqualTo(par.getT2()))
                .verifyComplete();
    }

    @Test
    void rechazaPrincipalOCredencialesNulos() {
        StepVerifier.create(autenticador.authenticate(pide(null, BasicMother.CLAVE)))
                .verifyErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(BadCredentialsException.class);
                    assertThat(error.getMessage()).doesNotContain(BasicMother.USUARIO, BasicMother.CLAVE);
                });
        StepVerifier.create(autenticador.authenticate(pide(BasicMother.USUARIO, null)))
                .verifyError(BadCredentialsException.class);
        StepVerifier.create(autenticador.authenticate(pide(null, null)))
                .verifyError(BadCredentialsException.class);
    }

    @Test
    void unNullConfiguradoNoCoincideConPrincipalOCredencialesNulos() {
        ReactiveAuthenticationManager conNull = AutenticacionBasic.autenticador("null", "null", false);

        StepVerifier.create(conNull.authenticate(pide(null, "null")))
                .verifyError(BadCredentialsException.class);
        StepVerifier.create(conNull.authenticate(pide("null", null)))
                .verifyError(BadCredentialsException.class);
        StepVerifier.create(conNull.authenticate(pide(null, null)))
                .verifyError(BadCredentialsException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = { "", " ", "   " })
    void alConstruirRechazaUnUsuarioVacioOEnBlanco(String usuario) {
        assertThatThrownBy(() -> AutenticacionBasic.autenticador(usuario, BasicMother.CLAVE, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("spring.security.basic.username")
                .hasMessageNotContaining(BasicMother.CLAVE);
    }

    @ParameterizedTest
    @ValueSource(strings = { "", " ", "   " })
    void alConstruirRechazaUnaClaveVaciaOEnBlanco(String clave) {
        assertThatThrownBy(() -> AutenticacionBasic.autenticador(BasicMother.USUARIO, clave, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("spring.security.basic.password")
                .hasMessageNotContaining(BasicMother.USUARIO);
    }

    @Test
    void enProdRechazaClaveMenorA32BytesUtf8() {
        String claveCorta = "a".repeat(31);
        String multibyteCorta = "á".repeat(15) + "a";

        for (String clave : java.util.List.of("clave-corta", claveCorta, multibyteCorta)) {
            assertThatThrownBy(() -> AutenticacionBasic.autenticador(BasicMother.USUARIO, clave, true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("spring.security.basic.password")
                    .hasMessageNotContaining(clave)
                    .hasMessageNotContaining(BasicMother.USUARIO);
        }
    }

    @Test
    void enProdAceptaClaveDeAlMenos32BytesUtf8() {
        String claveAscii32 = "a".repeat(32);
        String claveMultibyte32 = "á".repeat(16);

        StepVerifier.create(AutenticacionBasic.autenticador(BasicMother.USUARIO, claveAscii32, true)
                        .authenticate(pide(BasicMother.USUARIO, claveAscii32)))
                .assertNext(autenticacion -> assertThat(autenticacion.isAuthenticated()).isTrue())
                .verifyComplete();

        StepVerifier.create(AutenticacionBasic.autenticador(BasicMother.USUARIO, claveMultibyte32, true)
                        .authenticate(pide(BasicMother.USUARIO, claveMultibyte32)))
                .assertNext(autenticacion -> assertThat(autenticacion.isAuthenticated()).isTrue())
                .verifyComplete();
    }

    @Test
    void fueraDeProdAceptaClaveCorta() {
        ReactiveAuthenticationManager fueraDeProd =
                AutenticacionBasic.autenticador(BasicMother.USUARIO, "corta", false);

        StepVerifier.create(fueraDeProd.authenticate(pide(BasicMother.USUARIO, "corta")))
                .assertNext(autenticacion -> assertThat(autenticacion.isAuthenticated()).isTrue())
                .verifyComplete();
    }

    private Mono<String> mensajeDe(Authentication autenticacion) {
        return autenticador.authenticate(autenticacion)
                .map(a -> "autentico")
                .onErrorResume(error -> Mono.just(String.valueOf(error.getMessage())));
    }
}
