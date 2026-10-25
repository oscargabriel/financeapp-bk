package com.oscargabriel.financeapp.puente;

import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class PlanDelBotAdapterTest {

    private static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");

    @Mock
    private ResolvePlanPort planes;

    @InjectMocks
    private PlanDelBotAdapter puente;

    @Test
    void elPlanPagoTieneAccesoTotal() {
        when(planes.effective(USUARIO)).thenReturn(Mono.just(Plan.PAID));

        StepVerifier.create(puente.accesoTotal(USUARIO)).expectNext(true).verifyComplete();
    }

    @Test
    void elPlanGratisNoTieneAccesoTotal() {
        when(planes.effective(USUARIO)).thenReturn(Mono.just(Plan.FREE));

        StepVerifier.create(puente.accesoTotal(USUARIO)).expectNext(false).verifyComplete();
    }
}
