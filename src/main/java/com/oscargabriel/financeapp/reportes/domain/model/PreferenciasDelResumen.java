package com.oscargabriel.financeapp.reportes.domain.model;

import java.time.ZoneId;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;

/** La zona horaria y los formatos de fecha y de numeros del usuario para validar y formatear un resumen. */
public record PreferenciasDelResumen(ZoneId zona, DateFormat fechas, NumberFormat numeros) {
}
