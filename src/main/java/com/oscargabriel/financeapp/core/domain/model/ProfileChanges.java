package com.oscargabriel.financeapp.core.domain.model;

import java.util.Objects;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;

/**
 * Lo que un parche del perfil cambia respecto del perfil que leyo (FIN-240). Un campo en {@code null}
 * no cambia; {@code lastName} y {@code phone}, donde {@code null} tambien es un valor, lo deciden sus
 * booleanos: en {@code true} con valor {@code null} es borrar.
 */
public record ProfileChanges(
        String email,
        String firstName,
        boolean lastNameChanged,
        String lastName,
        boolean phoneChanged,
        String phone,
        String baseCurrencyCode,
        String timezone,
        Language language,
        DateFormat dateFormat,
        NumberFormat numberFormat) {

    /** Cada campo va solo si difiere de {@code actual}. */
    public static ProfileChanges between(UserProfile actual, UserProfile nuevo) {
        boolean lastNameChanged = !Objects.equals(actual.lastName(), nuevo.lastName());
        boolean phoneChanged = !Objects.equals(actual.phone(), nuevo.phone());
        return new ProfileChanges(
                cambia(actual.email(), nuevo.email()),
                cambia(actual.firstName(), nuevo.firstName()),
                lastNameChanged,
                lastNameChanged ? nuevo.lastName() : null,
                phoneChanged,
                phoneChanged ? nuevo.phone() : null,
                cambia(actual.baseCurrencyCode(), nuevo.baseCurrencyCode()),
                cambia(actual.timezone(), nuevo.timezone()),
                cambia(actual.language(), nuevo.language()),
                cambia(actual.dateFormat(), nuevo.dateFormat()),
                cambia(actual.numberFormat(), nuevo.numberFormat()));
    }

    private static <T> T cambia(T actual, T nuevo) {
        return Objects.equals(actual, nuevo) ? null : nuevo;
    }
}
