package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import java.util.List;
import java.util.Locale;

import com.oscargabriel.financeapp.core.domain.model.Language;

/**
 * El idioma que pide un navegador con Accept-Language, reducido a los que la app habla. Una cabecera
 * ausente, mal formada o sin ninguno de los dos cae en español: el registro no puede fallar por lo
 * que manda el cliente.
 */
final class IdiomaPreferido {

    private static final List<String> ADMITIDOS = List.of(Language.ES.code(), Language.EN.code());

    private IdiomaPreferido() {
    }

    static Language de(String acceptLanguage) {
        if (acceptLanguage == null) {
            return Language.ES;
        }
        try {
            List<Locale.LanguageRange> rangos = Locale.LanguageRange.parse(acceptLanguage);
            String elegido = Locale.lookupTag(rangos, ADMITIDOS);
            return elegido == null ? Language.ES : Language.of(elegido);
        } catch (IllegalArgumentException e) {
            return Language.ES;
        }
    }
}
