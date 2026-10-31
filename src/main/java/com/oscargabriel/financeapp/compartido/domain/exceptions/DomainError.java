package com.oscargabriel.financeapp.compartido.domain.exceptions;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Un error con la clave de su texto y no el texto: el dominio no sabe en que idioma se responde.
 * {@code clave} es una entrada de messages.properties y {@code argumentos} llenan sus {n}; la
 * resuelve el borde web con el idioma de la peticion.
 */
public record DomainError(String code, String clave, List<Object> argumentos, String field) {

    public DomainError {
        argumentos = argumentos == null ? List.of() : Collections.unmodifiableList(argumentos);
    }

    public static DomainError of(String code, String clave, String field) {
        return new DomainError(code, clave, List.of(), field);
    }

    public static DomainError of(String code, String clave, String field, Object... argumentos) {
        return new DomainError(code, clave, Arrays.asList(argumentos), field);
    }
}
