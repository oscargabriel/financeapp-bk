package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;

/**
 * Un UUID recibido como path o query param. Se parsea a mano porque la conversion fallida de Spring
 * sale como JSON_PARSING_ERROR sobre el cuerpo, enganoso para un parametro de la ruta.
 */
public final class UuidDelParametro {

    private UuidDelParametro() {
    }

    public static UUID parse(String valor, String descripcion, String campo) {
        if (valor == null) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, descripcion, campo);
        }
        try {
            return UUID.fromString(valor);
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, descripcion, campo, e);
        }
    }

    public static UUID parseId(String valor, String descripcion) {
        return parse(valor, descripcion, "id");
    }
}
