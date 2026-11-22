package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import static com.oscargabriel.financeapp.core.support.TransactionMother.conCuotasPlaneadas;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unGastoGuardado;
import static com.oscargabriel.financeapp.core.support.TransactionMother.unGastoPendiente;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.core.domain.model.Sharing;

class TransactionResponseTest {

    private static final Instant AHORA = Instant.parse("2026-09-21T00:00:00Z");

    @Test
    void lasCuotasPlaneadasDeUnPendienteSalenDelDominio() {
        TransactionResponse respuesta = TransactionResponse.from(
                conCuotasPlaneadas(unGastoPendiente(), 3), AHORA, Sharing.NONE);

        assertThat(respuesta.plannedInstallmentCount()).isEqualTo(3);
    }

    @Test
    void unMovimientoSinCuotasPlaneadasSaleEnNull() {
        TransactionResponse respuesta = TransactionResponse.from(unGastoGuardado(), AHORA, Sharing.NONE);

        assertThat(respuesta.plannedInstallmentCount()).isNull();
    }
}
