package com.oscargabriel.financeapp.compartido.infrastructure.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.util.ClassUtils;

import com.oscargabriel.financeapp.compartido.support.TextosReales;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

class TextoTraducidoMessageSourceAdapterTest {

    private static final Locale ES = Locale.of("es");
    private static final Locale EN = Locale.ENGLISH;

    private static final String PLURAL_ES = "La cuenta tiene {0,choice,1#1 movimiento programado|1<{0} movimientos programados}";
    private static final String PLURAL_EN = "The account has {0,choice,1#1 scheduled transaction|1<{0} scheduled transactions}";

    private final TextoTraducidoMessageSourceAdapter adapter = new TextoTraducidoMessageSourceAdapter(fuente());

    private static StaticMessageSource fuente() {
        StaticMessageSource fuente = new StaticMessageSource();
        fuente.addMessage("error.prueba.simple", ES, "No existe");
        fuente.addMessage("error.prueba.simple", EN, "Not found");
        fuente.addMessage("error.prueba.apostrofo", EN, "It doesn't exist");
        fuente.addMessage("error.prueba.con-argumento", ES, "La moneda {0} no esta activa");
        fuente.addMessage("error.prueba.con-argumento", EN, "The currency {0} is not active");
        fuente.addMessage("error.prueba.plural", ES, PLURAL_ES);
        fuente.addMessage("error.prueba.plural", EN, PLURAL_EN);
        return fuente;
    }

    @Test
    void resuelveLaClaveEnEspanol() {
        assertThat(adapter.texto("error.prueba.simple", List.of(), ES)).isEqualTo("No existe");
    }

    @Test
    void resuelveLaClaveEnIngles() {
        assertThat(adapter.texto("error.prueba.simple", List.of(), EN)).isEqualTo("Not found");
    }

    @Test
    void sinArgumentosUnApostrofoSaleLiteral() {
        assertThat(adapter.texto("error.prueba.apostrofo", List.of(), EN)).isEqualTo("It doesn't exist");
    }

    @Test
    void llenaElArgumento() {
        assertThat(adapter.texto("error.prueba.con-argumento", List.of("USD"), EN))
                .isEqualTo("The currency USD is not active");
    }

    @Test
    void elchoiceDistingueElSingularDelPlural() {
        assertThat(adapter.texto("error.prueba.plural", List.of(1L), ES)).isEqualTo("La cuenta tiene 1 movimiento programado");
        assertThat(adapter.texto("error.prueba.plural", List.of(3L), ES)).isEqualTo("La cuenta tiene 3 movimientos programados");
        assertThat(adapter.texto("error.prueba.plural", List.of(1L), EN)).isEqualTo("The account has 1 scheduled transaction");
        assertThat(adapter.texto("error.prueba.plural", List.of(3L), EN)).isEqualTo("The account has 3 scheduled transactions");
    }

    @Test
    void unaClaveInexistenteSeDevuelveTalCualSinFallar() {
        assertThat(adapter.texto("error.no.existe", List.of(), EN)).isEqualTo("error.no.existe");
        assertThat(adapter.texto("error.no.existe", List.of("x"), ES)).isEqualTo("error.no.existe");
    }

    @Test
    void sinIdiomaResuelveEnEspanol() {
        assertThat(adapter.texto("error.prueba.simple", List.of(), null)).isEqualTo("No existe");
    }

    private static TextoTraducidoMessageSourceAdapter adapterEnFrio() {
        ResourceBundle.clearCache(ClassUtils.getDefaultClassLoader());
        TextoTraducidoMessageSourceAdapter enFrio = new TextoTraducidoMessageSourceAdapter(TextosReales.fuente());
        enFrio.precargar();
        return enFrio;
    }

    private static Mono<String> textoEnHiloNoBloqueante(TextoTraducidoMessageSourceAdapter enFrio, Locale idioma) {
        return Mono.fromCallable(() -> enFrio.texto("error.servidor.inesperado", List.of(), idioma))
                .subscribeOn(Schedulers.parallel());
    }

    @Test
    void precargadoNoLeeElDiscoEnUnHiloNoBloqueante() {
        TextoTraducidoMessageSourceAdapter enFrio = adapterEnFrio();

        StepVerifier.create(textoEnHiloNoBloqueante(enFrio, ES))
                .expectNext("Ocurrio un error inesperado").verifyComplete();
        StepVerifier.create(textoEnHiloNoBloqueante(enFrio, EN))
                .expectNext("An unexpected error occurred").verifyComplete();
    }

    @Test
    void unaVarianteDelIdiomaUsaElBundleYaCargado() {
        TextoTraducidoMessageSourceAdapter enFrio = adapterEnFrio();

        StepVerifier.create(textoEnHiloNoBloqueante(enFrio, Locale.forLanguageTag("es-CO")))
                .expectNext("Ocurrio un error inesperado").verifyComplete();
        StepVerifier.create(textoEnHiloNoBloqueante(enFrio, Locale.FRENCH))
                .expectNext("Ocurrio un error inesperado").verifyComplete();
        StepVerifier.create(textoEnHiloNoBloqueante(enFrio, Locale.forLanguageTag("en-GB")))
                .expectNext("An unexpected error occurred").verifyComplete();
    }
}
