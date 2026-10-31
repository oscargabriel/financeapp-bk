package com.oscargabriel.financeapp.compartido.domain.exceptions;

import java.io.Serial;
import java.util.List;

import lombok.Getter;

/**
 * El mensaje de la excepcion es la clave del texto, no el texto: solo va al log. El texto de la
 * respuesta lo resuelve WebExceptionHandler con el idioma de la peticion.
 */
@Getter
public class DomainException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final ErrorCategory category;

    private final List<DomainError> errors;

    public DomainException(ErrorCategory category, ErrorCodes errorCode,
            String clave, String field) {
        super(clave);
        this.category = category;
        this.errors = List.of(DomainError.of(errorCode.getCode(), clave, field));
    }

    /** Preserva la causa raiz para el log cuando se envuelve una excepcion de bajo nivel. */
    public DomainException(ErrorCategory category, ErrorCodes errorCode,
            String clave, String field, Throwable cause) {
        super(clave, cause);
        this.category = category;
        this.errors = List.of(DomainError.of(errorCode.getCode(), clave, field));
    }

    private DomainException(ErrorCategory category, DomainError error, Throwable cause) {
        super(error.clave(), cause);
        this.category = category;
        this.errors = List.of(error);
    }

    /** El error de un argumento que el dominio rechazo, con su clave, sus argumentos y la causa para el log. */
    public static DomainException de(ErrorCategory category, ErrorCodes errorCode, String field,
            ArgumentoInvalidoException causa) {
        return new DomainException(category,
                DomainError.of(errorCode.getCode(), causa.clave(), field, causa.argumentos().toArray()), causa);
    }

    /** Varios errores en una sola respuesta: validacion que reporta todos los campos a la vez. */
    public DomainException(ErrorCategory category, List<DomainError> errors) {
        super(errors.isEmpty() ? "Bad Request" : errors.get(0).clave());
        this.category = category;
        this.errors = errors;
    }
}
