package com.oscargabriel.financeapp.telegram.domain.model;

import java.time.ZoneId;
import java.util.Locale;
import java.util.UUID;

/**
 * El usuario de FinanceApp al que esta vinculado un chat, con lo que el bot necesita para saludarlo, para
 * mostrarle las fechas en su zona (FIN-61) y para hablarle en su idioma (FIN-201).
 */
public record UsuarioDelBot(UUID id, String nombre, ZoneId zona, Locale idioma) {
}
