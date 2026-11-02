package com.oscargabriel.financeapp.core.domain.model;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

/** Como el usuario quiere ver los numeros (FIN-233): solo presentacion, el API envia los montos igual. */
public enum NumberFormat {
    DOT_COMMA("dot-comma"),
    COMMA_DOT("comma-dot");

    private final String code;

    NumberFormat(String code) {
        this.code = code;
    }

    /** El codigo en minusculas, tal como lo guarda finance.users.number_format. */
    public String code() {
        return code;
    }

    /** El formato inicial de un alta: el habitual del idioma. */
    public static NumberFormat forLanguage(Language language) {
        return language == Language.EN ? COMMA_DOT : DOT_COMMA;
    }

    /** Sin distinguir mayusculas. El formato ya lo valido el DTO: otro valor es un error de programacion. */
    public static NumberFormat of(String value) {
        for (NumberFormat format : values()) {
            if (format.code.equalsIgnoreCase(value)) {
                return format;
            }
        }
        throw new ArgumentoInvalidoException("error.formato-numero.no-admitido", value);
    }
}
