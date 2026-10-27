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
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.model.StoredPlan;
import com.oscargabriel.financeapp.core.domain.port.out.PlanQueryPort;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class ResolvePlanUseCaseTest {

    private static final Instant AHORA = RelojFijo.AHORA;
    private static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");

    @Mock
    private PlanQueryPort planes;

    private ResolvePlanUseCase useCase;

    @BeforeEach
    void preparar() {
        useCase = new ResolvePlanUseCase(planes, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    @Test
    void sinFilaEsGratis() {
        when(planes.findByUserId(USUARIO)).thenReturn(Mono.empty());

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.FREE).verifyComplete();
    }

    @Test
    void gratisEsGratis() {
        when(planes.findByUserId(USUARIO)).thenReturn(Mono.just(new StoredPlan(Plan.FREE, null)));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.FREE).verifyComplete();
    }

    @Test
    void cortesiaSinFinEsCortesia() {
        when(planes.findByUserId(USUARIO)).thenReturn(Mono.just(new StoredPlan(Plan.COURTESY, null)));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.COURTESY).verifyComplete();
    }

    @Test
    void cortesiaConFinFuturoEsCortesia() {
        when(planes.findByUserId(USUARIO))
                .thenReturn(Mono.just(new StoredPlan(Plan.COURTESY, AHORA.plusSeconds(60))));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.COURTESY).verifyComplete();
    }

    @Test
    void pagoConFinFuturoEsPago() {
        when(planes.findByUserId(USUARIO)).thenReturn(Mono.just(new StoredPlan(Plan.PAID, AHORA.plusSeconds(60))));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.PAID).verifyComplete();
    }

    @Test
    void cortesiaVencidaEsGratis() {
        when(planes.findByUserId(USUARIO))
                .thenReturn(Mono.just(new StoredPlan(Plan.COURTESY, AHORA.minusSeconds(60))));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.FREE).verifyComplete();
    }

    @Test
    void conFinEnElInstanteDelRelojEsGratis() {
        when(planes.findByUserId(USUARIO)).thenReturn(Mono.just(new StoredPlan(Plan.COURTESY, AHORA)));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.FREE).verifyComplete();
    }

    @Test
    void noCacheaElPlanYConsultaElPuertoEnCadaLlamada() {
        when(planes.findByUserId(USUARIO))
                .thenReturn(Mono.just(new StoredPlan(Plan.COURTESY, null)))
                .thenReturn(Mono.just(new StoredPlan(Plan.FREE, null)));

        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.COURTESY).verifyComplete();
        StepVerifier.create(useCase.effective(USUARIO)).expectNext(Plan.FREE).verifyComplete();

        verify(planes, times(2)).findByUserId(USUARIO);
    }
}
