package com.oscargabriel.financeapp.core.infrastructure.adapter.out.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

class RefreshTokenGeneratorAdapterTest {

    private final RefreshTokenGeneratorAdapter generador = new RefreshTokenGeneratorAdapter();

    /** 32 bytes en base64url sin relleno son 43 caracteres: 256 bits que no se adivinan. */
    @Test
    void generaUnValorDe256BitsEnBase64Url() {
        StepVerifier.create(generador.generar())
                .assertNext(valor -> assertThat(valor).hasSize(43).matches("[A-Za-z0-9_-]+"))
                .verifyComplete();
    }

    @Test
    void cadaValorEsDistinto() {
        StepVerifier.create(Mono.zip(generador.generar(), generador.generar()))
                .assertNext(par -> assertThat(par.getT1()).isNotEqualTo(par.getT2()))
                .verifyComplete();
    }

    /** Es lo que se guarda y lo que se busca: el mismo valor tiene que dar el mismo hash. */
    @Test
    void elHashEsDeterministaYDe64Hexadecimales() {
        StepVerifier.create(generador.generar())
                .assertNext(valor -> assertThat(generador.hash(valor))
                        .isEqualTo(generador.hash(valor))
                        .matches("[0-9a-f]{64}"))
                .verifyComplete();
    }

    /** El mismo SHA-256 que calcula test-data.sql con encode(sha256(...), 'hex'). */
    @Test
    void elHashEsElSha256EnHexadecimal() {
        assertThat(generador.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void elHashNoContieneElValor() {
        StepVerifier.create(Mono.zip(generador.generar(), generador.generar()))
                .assertNext(par -> assertThat(generador.hash(par.getT1()))
                        .doesNotContain(par.getT1())
                        .isNotEqualTo(generador.hash(par.getT2())))
                .verifyComplete();
    }

    @Test
    void generaFueraDeUnHiloNoBloqueable() {
        AtomicBoolean noBloqueable = new AtomicBoolean(true);

        StepVerifier.create(Mono.defer(generador::generar)
                        .doOnNext(valor -> noBloqueable.set(Schedulers.isInNonBlockingThread()))
                        .subscribeOn(Schedulers.parallel()))
                .assertNext(valor -> assertThat(valor).hasSize(43))
                .verifyComplete();

        assertThat(noBloqueable.get()).isFalse();
    }
}
