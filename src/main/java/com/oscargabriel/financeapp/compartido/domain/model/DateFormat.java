package com.oscargabriel.financeapp.compartido.domain.model;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

/** Como el usuario quiere ver las fechas (FIN-233): solo presentacion, el API las envia igual. */
public enum DateFormat {
    DMY("dmy", "dd/MM/yyyy"),
    MDY("mdy", "MM/dd/yyyy"),
    ISO("iso", "yyyy-MM-dd"),
    DMY_TEXT("dmy-text", "dd/MMM/yyyy");

    private final String code;
    private final String pattern;

    DateFormat(String code, String pattern) {
        this.code = code;
        this.pattern = pattern;
    }

    /** La fecha en este formato; el idioma solo cambia el mes de dmy-text, sin el punto que algunos idiomas agregan a la abreviatura. */
    public String format(LocalDate date, Locale locale) {
        return DateTimeFormatter.ofPattern(pattern, locale).format(date).replace(".", "");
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
