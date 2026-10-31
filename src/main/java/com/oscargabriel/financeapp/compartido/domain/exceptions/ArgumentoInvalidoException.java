package com.oscargabriel.financeapp.compartido.domain.exceptions;

import java.io.Serial;
import java.util.Arrays;
import java.util.List;

/**
 * Una IllegalArgumentException del dominio cuyo mensaje es la clave de su texto, con los valores que el
 * texto menciona. La resuelve el borde web con el idioma de la peticion, o el caso de uso que la
 * convierte en un DomainError.
 */
public class ArgumentoInvalidoException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final transient List<Object> argumentos;

    public ArgumentoInvalidoException(String clave, Object... argumentos) {
        super(clave);
        this.argumentos = Arrays.asList(argumentos);
    }

    public String clave() {
        return getMessage();
    }

    public List<Object> argumentos() {
        return argumentos;
    }
}
