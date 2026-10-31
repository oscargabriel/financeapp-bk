package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.UncategorizedR2dbcException;

import com.oscargabriel.financeapp.compartido.support.TextoEnEspanol;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;

import io.r2dbc.spi.R2dbcNonTransientResourceException;

class SinTasaDeCambioTest {

    private static UncategorizedR2dbcException deLaBase(String sqlState) {
        return new UncategorizedR2dbcException("INSERT", "INSERT INTO finance.transactions ...",
                new R2dbcNonTransientResourceException("No hay tasa de cambio USD→EUR para el movimiento", sqlState));
    }

    @Test
    void elFx001DelTriggerEsUn502SinDetalleInterno() {
        Throwable traducido = SinTasaDeCambio.traducir(deLaBase("FX001"));

        assertThat(traducido).isInstanceOf(DomainException.class);
        DomainException bre = (DomainException) traducido;
        assertThat(bre.getCategory()).isEqualTo(ErrorCategory.UPSTREAM_FAILURE);
        assertThat(bre.getErrors()).singleElement().satisfies(detalle -> {
            assertThat(detalle.code()).isEqualTo(ErrorCodes.EXTERNAL_SERVICE_ERROR.getCode());
            assertThat(detalle.field()).isEqualTo("server");
            assertThat(TextoEnEspanol.es(detalle)).doesNotContain("USD→EUR", "INSERT", "FX001");
        });
    }

    @Test
    void otroErrorDeLaBasePasaIgual() {
        UncategorizedR2dbcException otro = deLaBase("23514");

        assertThat(SinTasaDeCambio.traducir(otro)).isSameAs(otro);
    }
}
