package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;

class UuidDelParametroTest {

    private static final String ID_VALIDO = "00000000-0000-7000-8000-000000000001";

    @Test
    void parseDevuelveElUuidCuandoEsValido() {
        assertThat(UuidDelParametro.parse(ID_VALIDO, "error.validacion.id-grupo-uuid", "groupId"))
                .isEqualTo(UUID.fromString(ID_VALIDO));
    }

    @Test
    void parseIdUsaElCampoIdPorDefecto() {
        assertThat(UuidDelParametro.parseId(ID_VALIDO, "error.validacion.id-cuenta-uuid"))
                .isEqualTo(UUID.fromString(ID_VALIDO));
    }

    @Test
    void parseLanzaValidationErrorCuandoElTextoEsInvalido() {
        assertThatThrownBy(() -> UuidDelParametro.parse("no-es-uuid", "error.validacion.id-grupo-uuid", "groupId"))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(e.getErrors()).singleElement().satisfies(error -> {
                        assertThat(error).isEqualTo(DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(),
                                "error.validacion.id-grupo-uuid", "groupId"));
                    });
                });
    }

    @Test
    void parseIdLanzaValidationErrorConCampoIdCuandoEsNull() {
        assertThatThrownBy(() -> UuidDelParametro.parseId(null, "error.validacion.id-cuenta-uuid"))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.getCategory()).isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(e.getErrors()).singleElement().satisfies(error -> {
                        assertThat(error).isEqualTo(DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(),
                                "error.validacion.id-cuenta-uuid", "id"));
                    });
                });
    }
}
