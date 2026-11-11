package com.oscargabriel.financeapp.core.infrastructure.adapter.out.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

class BCryptPasswordHasherAdapterTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();

    private final BCryptPasswordHasherAdapter hasher = new BCryptPasswordHasherAdapter(encoder);

    @Test
    void devuelveUnHashVerificableQueNoContieneLaClave() {
        StepVerifier.create(hasher.hash("unaClaveLarga"))
                .assertNext(hash -> {
                    assertThat(hash).doesNotContain("unaClaveLarga");
                    assertThat(encoder.matches("unaClaveLarga", hash)).isTrue();
                })
                .verifyComplete();
    }

    /** La sal es distinta en cada llamada: dos usuarios con la misma clave no comparten hash. */
    @Test
    void noRepiteElHashParaLaMismaClave() {
        StepVerifier.create(Mono.zip(hasher.hash("unaClaveLarga"), hasher.hash("unaClaveLarga")))
                .assertNext(par -> assertThat(par.getT1()).isNotEqualTo(par.getT2()))
                .verifyComplete();
    }

    @Test
    void reconoceLaClaveQueGeneroElHash() {
        StepVerifier.create(hasher.hash("unaClaveLarga").flatMap(hash -> hasher.matches("unaClaveLarga", hash)))
                .expectNext(true)
                .verifyComplete();
    }

    @Test
    void rechazaCualquierOtraClave() {
        StepVerifier.create(hasher.hash("unaClaveLarga").flatMap(hash -> hasher.matches("otraClave", hash)))
                .expectNext(false)
                .verifyComplete();
    }

    @Test
    void elSenueloEsUnHashDelMismoAlgoritmoYCostoQueElEncoder() {
        String senuelo = hasher.decoyHash();

        StepVerifier.create(hasher.hash("unaClaveLarga"))
                .assertNext(hash -> assertThat(senuelo).hasSameSizeAs(hash))
                .verifyComplete();
        assertThat(senuelo).startsWith("$2");
        assertThat(encoder.upgradeEncoding(senuelo)).isFalse();
        StepVerifier.create(hasher.matches("cualquierClave", senuelo)).expectNext(false).verifyComplete();
    }

    @Test
    void elSenueloEsElMismoEnCadaLlamada() {
        assertThat(hasher.decoyHash()).isEqualTo(hasher.decoyHash());
    }

    @Test
    void dosAdaptersTienenSenuelosDistintos() {
        assertThat(new BCryptPasswordHasherAdapter(encoder).decoyHash()).isNotEqualTo(hasher.decoyHash());
    }

    /**
     * El hash del escenario de docs/database/test-data.sql. Si alguien lo regenera sin actualizar
     * la clave documentada, los requests de login de bruno/auth/ se caen sin decir por que.
     */
    @Test
    void verificaElHashDelUsuarioDePruebas() {
        String hashDelEscenario = "$2a$10$a1kFiM14Uwu.ShxTcDB0seZDpwZFth4V8tIwytSj8jR46/UK1cAmy";

        StepVerifier.create(hasher.matches("claveDePrueba123", hashDelEscenario))
                .expectNext(true)
                .verifyComplete();
    }

    /** El cálculo de BCrypt no puede correr en un hilo no bloqueable (Netty, parallel). */
    @Test
    void hasheaFueraDelHiloQueLoPide() {
        EncoderQueAnotaElHilo anotador = new EncoderQueAnotaElHilo(encoder);
        BCryptPasswordHasherAdapter adapter = new BCryptPasswordHasherAdapter(anotador);
        anotador.noBloqueable.clear();

        StepVerifier.create(Mono.defer(() -> adapter.hash("unaClaveLarga")).subscribeOn(Schedulers.parallel()))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(anotador.noBloqueable).containsExactly(false);
    }

    @Test
    void verificaFueraDelHiloQueLoPide() {
        EncoderQueAnotaElHilo anotador = new EncoderQueAnotaElHilo(encoder);
        BCryptPasswordHasherAdapter adapter = new BCryptPasswordHasherAdapter(anotador);
        String hash = encoder.encode("unaClaveLarga");
        anotador.noBloqueable.clear();

        StepVerifier.create(
                        Mono.defer(() -> adapter.matches("unaClaveLarga", hash)).subscribeOn(Schedulers.parallel()))
                .expectNext(true)
                .verifyComplete();

        assertThat(anotador.noBloqueable).containsExactly(false);
    }

    private static final class EncoderQueAnotaElHilo implements PasswordEncoder {

        final List<Boolean> noBloqueable = new CopyOnWriteArrayList<>();

        private final PasswordEncoder real;

        EncoderQueAnotaElHilo(PasswordEncoder real) {
            this.real = real;
        }

        @Override
        public String encode(CharSequence rawPassword) {
            noBloqueable.add(Schedulers.isInNonBlockingThread());
            return real.encode(rawPassword);
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            noBloqueable.add(Schedulers.isInNonBlockingThread());
            return real.matches(rawPassword, encodedPassword);
        }
    }
}
