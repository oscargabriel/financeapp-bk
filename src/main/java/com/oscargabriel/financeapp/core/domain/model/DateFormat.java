package com.oscargabriel.financeapp.core.domain.model;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

/** Como el usuario quiere ver las fechas (FIN-233): solo presentacion, el API las envia igual. */
public enum DateFormat {
    DMY("dmy"),
    MDY("mdy"),
    ISO("iso"),
    DMY_TEXT("dmy-text");

    private final String code;

    DateFormat(String code) {
        this.code = code;
    }

    /** El codigo en minusculas, tal como lo guarda finance.users.date_format. */
    public String code() {
        return code;
    }

    /** Sin distinguir mayusculas. El formato ya lo valido el DTO: otro valor es un error de programacion. */
    public static DateFormat of(String value) {
        for (DateFormat format : values()) {
            if (format.code.equalsIgnoreCase(value)) {
                return format;
            }
        }
        throw new ArgumentoInvalidoException("error.formato-fecha.no-admitido", value);
    }
}
