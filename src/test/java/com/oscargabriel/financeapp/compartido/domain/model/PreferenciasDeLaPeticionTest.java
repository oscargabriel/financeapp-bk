package com.oscargabriel.financeapp.compartido.domain.model;

import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class PreferenciasDeLaPeticionTest {

    private static final UUID ANA = UUID.fromString("10000000-0000-7000-8000-000000000001");

    private static final UUID LUIS = UUID.fromString("10000000-0000-7000-8000-000000000002");

    private static final PreferenciasDeLaPeticion DE_ANA =
            new PreferenciasDeLaPeticion(ANA, ZoneId.of("America/Bogota"), "COP");

    @Test
    void emiteLasPreferenciasSiElContextoLasTraeYSonDeEseUsuario() {
        StepVerifier.create(PreferenciasDeLaPeticion.de(ANA).contextWrite(DE_ANA::enContexto))
                .expectNext(DE_ANA)
                .verifyComplete();
    }

    @Test
    void completaVacioSinPreferenciasEnElContexto() {
        StepVerifier.create(PreferenciasDeLaPeticion.de(ANA))
                .verifyComplete();
    }

    @Test
    void completaVacioSiLasPreferenciasDelContextoSonDeOtroUsuario() {
        StepVerifier.create(PreferenciasDeLaPeticion.de(LUIS).contextWrite(DE_ANA::enContexto))
                .verifyComplete();
    }

    @Test
    void noPisaLoQueYaHabiaEnElContexto() {
        StepVerifier.create(Mono.deferContextual(contexto -> Mono.just(contexto.getOrDefault("otro", "")))
                .contextWrite(DE_ANA::enContexto)
                .contextWrite(contexto -> contexto.put("otro", "valor")))
                .expectNext("valor")
                .verifyComplete();
    }
}
