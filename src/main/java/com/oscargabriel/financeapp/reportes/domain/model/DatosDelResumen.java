package com.oscargabriel.financeapp.reportes.domain.model;

import java.time.ZoneId;
import java.util.List;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;

/**
 * Lo que el modulo recibe de afuera para armar un resumen: la moneda base, la zona y los formatos de fecha y de
 * numeros del usuario, y sus movimientos.
 */
public record DatosDelResumen(String monedaBase, ZoneId zona, DateFormat fechas, NumberFormat numeros,
        List<MovimientoDelResumen> movimientos) {
}
