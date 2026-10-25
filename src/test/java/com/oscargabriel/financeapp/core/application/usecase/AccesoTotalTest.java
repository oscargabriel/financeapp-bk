package com.oscargabriel.financeapp.core.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.oscargabriel.financeapp.compartido.domain.exceptions.BadRequestException;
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
                    BadRequestException rechazo = (BadRequestException) e;
                    assertThat(rechazo.getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(rechazo.getErrorResponse().getErrors()).singleElement().satisfies(d -> {
                        assertThat(d.getCode()).isEqualTo(ErrorCodes.FULL_ACCESS_REQUIRED.getCode());
                        assertThat(d.getField()).isEqualTo("plan");
                    });
                })
                .verify();
    }

    @Test
    void elRechazoLlevaElFieldQueSePide() {
        BadRequestException rechazo = AccesoTotal.rechazo("ids[1]");

        assertThat(rechazo.getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(rechazo.getErrorResponse().getErrors()).singleElement().satisfies(d -> {
            assertThat(d.getCode()).isEqualTo("FULL_ACCESS_REQUIRED");
            assertThat(d.getField()).isEqualTo("ids[1]");
            assertThat(d.getDescription()).isEqualTo("Requiere acceso total");
        });
    }

    @Test
    void elDetalleLlevaElCodeYElFieldQueSePide() {
        assertThat(AccesoTotal.detalle("ids[2]")).satisfies(d -> {
            assertThat(d.getCode()).isEqualTo(ErrorCodes.FULL_ACCESS_REQUIRED.getCode());
            assertThat(d.getField()).isEqualTo("ids[2]");
        });
    }
}
