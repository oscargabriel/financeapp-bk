package com.oscargabriel.financeapp.compartido.domain.exceptions;

import java.io.Serial;
import java.time.Duration;

import lombok.Getter;

/**
 * Un limite de uso superado: sale como 429 con Retry-After. Lleva lo que falta para reintentar; el
 * handler lo redondea a segundos enteros hacia arriba, con minimo 1.
 */
@Getter
public class DemasiadasPeticionesException extends DomainException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Duration espera;

    public DemasiadasPeticionesException(String clave, String field, Duration espera) {
        super(ErrorCategory.TOO_MANY_REQUESTS, ErrorCodes.TOO_MANY_REQUESTS, clave, field);
        this.espera = espera;
    }
}
