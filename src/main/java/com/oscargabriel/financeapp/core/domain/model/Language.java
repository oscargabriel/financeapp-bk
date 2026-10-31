package com.oscargabriel.financeapp.core.domain.model;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

/** El idioma del usuario: el que elige para la app y con el que se copia su semilla de categorias (FIN-188). */
public enum Language {
    ES("es"),
    EN("en");

    private final String code;

    Language(String code) {
        this.code = code;
    }

    /** El codigo de dos letras en minusculas, tal como lo guarda finance.users.language. */
    public String code() {
        return code;
    }

    /** Sin distinguir mayusculas. El formato ya lo valido el DTO: otro valor es un error de programacion. */
    public static Language of(String value) {
        for (Language language : values()) {
            if (language.code.equalsIgnoreCase(value)) {
                return language;
            }
        }
        throw new ArgumentoInvalidoException("error.idioma.no-admitido", value);
    }
}
