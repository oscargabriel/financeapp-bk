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
    void unErrorLlevaLaClaveYSusArgumentos() {
        var error = DomainError.of("RESOURCE_IN_USE", "error.cuenta.con-programados", "id", 3L, "COP");

        assertThat(error.clave()).isEqualTo("error.cuenta.con-programados");
        assertThat(error.argumentos()).containsExactly(3L, "COP");
        assertThat(error.field()).isEqualTo("id");
    }

    @Test
    void sinArgumentosLaListaEstaVaciaYDosErroresIgualesSonIguales() {
        var error = DomainError.of("NOT_FOUND", "error.cuenta.no-existe", "id");

        assertThat(error.argumentos()).isEmpty();
        assertThat(error).isEqualTo(DomainError.of("NOT_FOUND", "error.cuenta.no-existe", "id"));
        assertThat(new DomainError("NOT_FOUND", "error.cuenta.no-existe", null, "id")).isEqualTo(error);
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

    @Test
    void deUnArgumentoInvalidoConservaLaClaveLosArgumentosYLaCausa() {
        var causa = new ArgumentoInvalidoException("error.rango.desde-posterior", "2026-03", "2026-01");

        var ex = DomainException.de(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, "from", causa);

        assertThat(ex.getCause()).isSameAs(causa);
        assertThat(ex.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
        assertThat(ex.getMessage()).isEqualTo("error.rango.desde-posterior");
        assertThat(ex.getErrors()).containsExactly(DomainError.of("VALIDATION_ERROR",
                "error.rango.desde-posterior", "from", "2026-03", "2026-01"));
    }
}
