package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;

/**
 * Un dia (yyyy-MM-dd) recibido como query param. Se parsea a mano porque la conversion fallida de Spring
 * sale como un error sobre el body, enganoso para un parametro de la URL. Lo comparten los controllers de
 * reportes de los distintos modulos.
 */
public final class DiaDelQuery {

    private static final Pattern FORMATO_DIA = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");

    private DiaDelQuery() {
    }

    public static LocalDate parse(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw invalido("error.validacion.fecha-obligatoria-formato", campo, null);
        }
        try {
            if (!FORMATO_DIA.matcher(valor).matches()) {
                throw new DateTimeParseException("formato invalido", valor, 0);
            }
            return LocalDate.parse(valor);
        } catch (DateTimeParseException e) {
            throw invalido("error.validacion.fecha-dia-existente", campo, e);
        }
    }

    private static DomainException invalido(String mensaje, String campo, Exception causa) {
        return new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, mensaje, campo, causa);
    }
}
