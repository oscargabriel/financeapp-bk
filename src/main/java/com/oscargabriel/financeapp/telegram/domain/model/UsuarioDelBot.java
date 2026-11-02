package com.oscargabriel.financeapp.telegram.domain.model;

import java.time.ZoneId;
import java.util.Locale;
import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;

/**
 * El usuario de FinanceApp al que esta vinculado un chat, con lo que el bot necesita para saludarlo, para
 * mostrarle las fechas en su zona (FIN-61), para hablarle en su idioma (FIN-201) y para escribir las fechas y los
 * montos como el los eligio (FIN-236).
 */
public record UsuarioDelBot(UUID id, String nombre, ZoneId zona, Locale idioma, DateFormat fechas,
        NumberFormat numeros) {
}
