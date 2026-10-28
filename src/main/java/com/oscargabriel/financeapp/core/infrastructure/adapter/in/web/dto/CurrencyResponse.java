package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.util.Map;

import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.Language;

public record CurrencyResponse(String code, String name, String symbol) {

    /** Los nombres en ingles de la semilla; una moneda que no este aqui sale con el nombre guardado (FIN-191). */
    private static final Map<String, String> NOMBRES_EN = Map.of(
            "COP", "Colombian peso",
            "USD", "US dollar",
            "EUR", "Euro",
            "MXN", "Mexican peso",
            "VES", "Venezuelan bolívar",
            "ARS", "Argentine peso",
            "CLP", "Chilean peso",
            "PEN", "Peruvian sol",
            "BRL", "Brazilian real");

    public static CurrencyResponse from(Currency currency, Language language) {
        String name = switch (language) {
            case ES -> currency.name();
            case EN -> NOMBRES_EN.getOrDefault(currency.code(), currency.name());
        };
        return new CurrencyResponse(currency.code(), name, currency.symbol());
    }
}
