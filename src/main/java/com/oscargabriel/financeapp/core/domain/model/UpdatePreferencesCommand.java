package com.oscargabriel.financeapp.core.domain.model;

/** El parche de las preferencias tal como llega, antes de normalizarse. Null no cambia. */
public record UpdatePreferencesCommand(
        String language,
        String dateFormat,
        String numberFormat,
        String baseCurrencyCode) {
}
