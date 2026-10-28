package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.support.TextoEnEspanol;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class AccesoTotalTest {

    private static final UUID USER_ID = UUID.fromString("10000000-0000-7000-8000-000000000001");

    @Test
    void conAccesoTotalCompletaVacio() {
        ResolvePlanPort planes = id -> Mono.just(Plan.PAID);

        StepVerifier.create(AccesoTotal.exigir(planes, USER_ID)).verifyComplete();
    }

    @Test
    void enGratisFallaConElRechazoSobrePlan() {
        ResolvePlanPort planes = id -> Mono.just(Plan.FREE);

        StepVerifier.create(AccesoTotal.exigir(planes, USER_ID))
                .expectErrorSatisfies(e -> {
                    DomainException rechazo = (DomainException) e;
                    assertThat(rechazo.getCategory()).isEqualTo(ErrorCategory.FORBIDDEN);
                    assertThat(rechazo.getErrors()).singleElement().satisfies(d -> {
                        assertThat(d.code()).isEqualTo(ErrorCodes.FULL_ACCESS_REQUIRED.getCode());
                        assertThat(d.field()).isEqualTo("plan");
                    });
                })
                .verify();
    }

    @Test
    void elRechazoLlevaElFieldQueSePide() {
        DomainException rechazo = AccesoTotal.rechazo("ids[1]");

        assertThat(rechazo.getCategory()).isEqualTo(ErrorCategory.FORBIDDEN);
        assertThat(rechazo.getErrors()).singleElement().satisfies(d -> {
            assertThat(d.code()).isEqualTo("FULL_ACCESS_REQUIRED");
            assertThat(d.field()).isEqualTo("ids[1]");
            assertThat(TextoEnEspanol.es(d)).isEqualTo("Requiere acceso total");
        });
    }

    @Test
    void elDetalleLlevaElCodeYElFieldQueSePide() {
        assertThat(AccesoTotal.detalle("ids[2]")).satisfies(d -> {
            assertThat(d.code()).isEqualTo(ErrorCodes.FULL_ACCESS_REQUIRED.getCode());
            assertThat(d.field()).isEqualTo("ids[2]");
        });
    }
}
