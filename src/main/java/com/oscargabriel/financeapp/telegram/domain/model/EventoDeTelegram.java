package com.oscargabriel.financeapp.telegram.domain.model;

import java.util.Locale;

/** Lo que trae un update que el bot atiende: un mensaje o el toque de un boton (FIN-61). */
public sealed interface EventoDeTelegram permits MensajeDeTelegram, BotonDeTelegram {

    /** El language_code de quien escribe o toca, tal como lo manda Telegram. Nulo si no llega. */
    String codigoDeIdioma();

    /**
     * El idioma de los textos para quien todavia no se conoce como usuario: ingles si el codigo empieza por en, sin
     * distinguir mayusculas; espanol con cualquier otro valor o sin el (FIN-201).
     */
    default Locale idiomaDeTelegram() {
        String codigo = codigoDeIdioma();
        boolean ingles = codigo != null && codigo.regionMatches(true, 0, "en", 0, 2);
        return Locale.of(ingles ? "en" : "es");
    }
}
