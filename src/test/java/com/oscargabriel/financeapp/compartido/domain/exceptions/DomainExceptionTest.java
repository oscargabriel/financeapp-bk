package com.oscargabriel.financeapp.compartido.domain.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class DomainExceptionTest {

    @Test
    void sinDetallesElMensajeEsGenerico() {
        var ex = new DomainException(ErrorCategory.INVALID_INPUT, List.of());

        assertThat(ex.getMessage()).isEqualTo("Bad Request");
        assertThat(ex.getErrors()).isEmpty();
    }

    @Test
    void conDetallesElMensajeEsLaDescripcionDelPrimero() {
        var detalles = List.of(
                DomainError.of("VALIDATION_ERROR", "El monto debe ser positivo", "[0].amount"),
                DomainError.of("VALIDATION_ERROR", "La fecha es obligatoria", "[1].date"));

        var ex = new DomainException(ErrorCategory.INVALID_INPUT, detalles);

        assertThat(ex.getMessage()).isEqualTo("El monto debe ser positivo");
        assertThat(ex.getErrors()).isEqualTo(detalles);
        assertThat(ex.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
    }

    @Test
    void conUnCodigoGuardaUnSoloErrorConLaCategoria() {
        var ex = new DomainException(ErrorCategory.CONFLICT, ErrorCodes.DUPLICATE_RESOURCE,
                "El correo ya esta registrado", "email");

        assertThat(ex.getCategory()).isEqualTo(ErrorCategory.CONFLICT);
        assertThat(ex.getMessage()).isEqualTo("El correo ya esta registrado");
        assertThat(ex.getErrors()).containsExactly(
                DomainError.of("DUPLICATE_RESOURCE", "El correo ya esta registrado", "email"));
        assertThat(ex.getCause()).isNull();
    }

    @Test
    void conservaLaCausaRaiz() {
        var causa = new IllegalStateException("timeout");

        var ex = new DomainException(ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.INTERNAL_SERVER_ERROR,
                "El proveedor no responde", "server", causa);

        assertThat(ex.getCause()).isSameAs(causa);
        assertThat(ex.getCategory()).isEqualTo(ErrorCategory.UPSTREAM_FAILURE);
        assertThat(ex.getErrors()).hasSize(1);
    }
}
