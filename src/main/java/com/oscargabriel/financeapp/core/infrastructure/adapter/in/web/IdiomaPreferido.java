package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.IdiomaDeLaPeticion;
import com.oscargabriel.financeapp.core.domain.model.Language;

/**
 * El idioma que pide un navegador con Accept-Language, reducido a los que la app habla. Una cabecera
 * ausente, mal formada o sin ninguno de los dos cae en español: el registro no puede fallar por lo
 * que manda el cliente. La reduccion es la misma de IdiomaDeLaPeticion.
 */
final class IdiomaPreferido {

    private IdiomaPreferido() {
    }

    static Language de(String acceptLanguage) {
        return Language.of(IdiomaDeLaPeticion.codigoDe(acceptLanguage));
    }
}
