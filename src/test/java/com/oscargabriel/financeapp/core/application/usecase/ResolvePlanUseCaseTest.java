package com.oscargabriel.financeapp.core.application.usecase;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.compartido.support.RelojFijo;
import com.oscargabriel.financeapp.core.domain.model.Courtesy;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.port.out.CourtesyQueryPort;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class ResolvePlanUseCaseTest {

    private static final Instant AHORA = RelojFijo.AHORA;
    private static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");

    @Mock
    private CourtesyQueryPort cortesias;

    private ResolvePlanUseCase useCase;

    @BeforeEach
    void preparar() {
        useCase = new ResolvePlanUseCase(cortesias, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    @Test
    void sinCortesiaEsGratis() {
        when(cortesias.findByUserId(USUARIO)).thenReturn(Mono.empty());

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.FREE).verifyComplete();
    }

    @Test
    void conCortesiaSinFinEsPago() {
        when(cortesias.findByUserId(USUARIO)).thenReturn(Mono.just(new Courtesy(null)));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.PAID).verifyComplete();
    }

    @Test
    void conCortesiaConFinFuturoEsPago() {
        when(cortesias.findByUserId(USUARIO)).thenReturn(Mono.just(new Courtesy(AHORA.plusSeconds(60))));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.PAID).verifyComplete();
    }

    @Test
    void conCortesiaVencidaEsGratis() {
        when(cortesias.findByUserId(USUARIO)).thenReturn(Mono.just(new Courtesy(AHORA.minusSeconds(60))));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.FREE).verifyComplete();
    }

    @Test
    void conFinEnElInstanteDelRelojEsGratis() {
        when(cortesias.findByUserId(USUARIO)).thenReturn(Mono.just(new Courtesy(AHORA)));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.FREE).verifyComplete();
    }

    @Test
    void noCacheaLaCortesiaYConsultaElPuertoEnCadaLlamada() {
        when(cortesias.findByUserId(USUARIO))
                .thenReturn(Mono.just(new Courtesy(null)))
                .thenReturn(Mono.empty());

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.PAID).verifyComplete();
        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.FREE).verifyComplete();

        verify(cortesias, times(2)).findByUserId(USUARIO);
    }
}
