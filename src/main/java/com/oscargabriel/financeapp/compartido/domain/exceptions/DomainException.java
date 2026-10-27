package com.oscargabriel.financeapp.compartido.domain.exceptions;

import java.io.Serial;
import java.util.List;

import lombok.Getter;

@Getter
public class DomainException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final ErrorCategory category;

    private final List<DomainError> errors;

    public DomainException(ErrorCategory category, ErrorCodes errorCode,
            String description, String field) {
        super(description);
        this.category = category;
        this.errors = List.of(DomainError.of(errorCode.getCode(), description, field));
    }

    /** Preserva la causa raiz para el log cuando se envuelve una excepcion de bajo nivel. */
    public DomainException(ErrorCategory category, ErrorCodes errorCode,
            String description, String field, Throwable cause) {
        super(description, cause);
        this.category = category;
        this.errors = List.of(DomainError.of(errorCode.getCode(), description, field));
    }

    /** Varios errores en una sola respuesta: validacion que reporta todos los campos a la vez. */
    public DomainException(ErrorCategory category, List<DomainError> errors) {
        super(errors.isEmpty() ? "Bad Request" : errors.get(0).description());
        this.category = category;
        this.errors = errors;
    }
}
