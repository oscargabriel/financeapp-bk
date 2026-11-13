package com.oscargabriel.financeapp.core.application.usecase;

import static com.oscargabriel.financeapp.core.support.UserMother.unPerfil;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.compartido.domain.model.PreferenciasDeLaPeticion;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class ZonaDelUsuarioTest {

    private static final UUID ANA = UUID.fromString("10000000-0000-7000-8000-000000000001");

    private static final UUID LUIS = UUID.fromString("10000000-0000-7000-8000-000000000002");

    private static final PreferenciasDeLaPeticion DE_ANA =
            new PreferenciasDeLaPeticion(ANA, ZoneId.of("Europe/Madrid"), "EUR");

    @Mock
    private UserRepositoryPort usuarios;

    @Test
    void conLasPreferenciasDelMismoUsuarioEnElContextoDevuelveSuZonaSinTocarElPuerto() {
        StepVerifier.create(ZonaDelUsuario.de(usuarios, ANA).contextWrite(DE_ANA::enContexto))
                .expectNext(ZoneId.of("Europe/Madrid"))
                .verifyComplete();

        verifyNoInteractions(usuarios);
    }

    @Test
    void sinContextoLeeElPerfilComoAntes() {
        when(usuarios.findActiveProfile(ANA)).thenReturn(Mono.just(unPerfil()));

        StepVerifier.create(ZonaDelUsuario.de(usuarios, ANA))
                .expectNext(ZoneId.of("America/Bogota"))
                .verifyComplete();
    }

    @Test
    void conLasPreferenciasDeOtroUsuarioLeeElPerfilDelPedido() {
        when(usuarios.findActiveProfile(LUIS)).thenReturn(Mono.just(unPerfil()));

        StepVerifier.create(ZonaDelUsuario.de(usuarios, LUIS).contextWrite(DE_ANA::enContexto))
                .expectNext(ZoneId.of("America/Bogota"))
                .verifyComplete();

        verify(usuarios).findActiveProfile(LUIS);
    }
}
