package com.oscargabriel.financeapp.ia.domain.model;

import java.util.Locale;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;

/** Lo que el asistente toma del perfil para escribir su respuesta: el idioma y los formatos de fecha y de numero. */
public record PreferenciasDelUsuario(Locale idioma, DateFormat fechas, NumberFormat numeros) {

    /** Para un usuario que no aparece: espanol, dd/MM/yyyy y 1.234,5. */
    public static final PreferenciasDelUsuario POR_DEFECTO =
            new PreferenciasDelUsuario(Locale.of("es"), DateFormat.DMY, NumberFormat.DOT_COMMA);
}
