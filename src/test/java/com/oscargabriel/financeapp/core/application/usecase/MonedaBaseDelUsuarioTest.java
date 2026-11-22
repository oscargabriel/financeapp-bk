package com.oscargabriel.financeapp.core.application.usecase;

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
import com.oscargabriel.financeapp.core.domain.port.out.TransactionReportQueryPort;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class MonedaBaseDelUsuarioTest {

    private static final UUID ANA = UUID.fromString("10000000-0000-7000-8000-000000000001");

    private static final UUID LUIS = UUID.fromString("10000000-0000-7000-8000-000000000002");

    private static final PreferenciasDeLaPeticion DE_ANA =
            new PreferenciasDeLaPeticion(ANA, ZoneId.of("Europe/Madrid"), "EUR");

    @Mock
    private TransactionReportQueryPort reportes;

    @Test
    void conLasPreferenciasDelMismoUsuarioEnElContextoDevuelveSuMonedaSinTocarElPuerto() {
        StepVerifier.create(MonedaBaseDelUsuario.de(reportes, ANA).contextWrite(DE_ANA::enContexto))
                .expectNext("EUR")
                .verifyComplete();

        verifyNoInteractions(reportes);
    }

    @Test
    void sinContextoLeeLaMonedaDelPuertoComoAntes() {
        when(reportes.findBaseCurrency(ANA)).thenReturn(Mono.just("COP"));

        StepVerifier.create(MonedaBaseDelUsuario.de(reportes, ANA))
                .expectNext("COP")
                .verifyComplete();
    }

    @Test
    void conLasPreferenciasDeOtroUsuarioLeeLaMonedaDelPedido() {
        when(reportes.findBaseCurrency(LUIS)).thenReturn(Mono.just("USD"));

        StepVerifier.create(MonedaBaseDelUsuario.de(reportes, LUIS).contextWrite(DE_ANA::enContexto))
                .expectNext("USD")
                .verifyComplete();

        verify(reportes).findBaseCurrency(LUIS);
    }
}
