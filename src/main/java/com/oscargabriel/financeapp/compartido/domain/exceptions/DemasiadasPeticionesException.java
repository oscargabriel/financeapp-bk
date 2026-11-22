package com.oscargabriel.financeapp.compartido.domain.exceptions;

import java.io.Serial;
import java.time.Duration;

import lombok.Getter;

/**
 * Un limite de uso superado. Lleva el tiempo que falta para reintentar.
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

    public long segundosDeEspera() {
        long segundos = espera.toSeconds() + (espera.toNanosPart() > 0 ? 1 : 0);
        return Math.max(1, segundos);
    }
}
