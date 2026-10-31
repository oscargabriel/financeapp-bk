package com.oscargabriel.financeapp.reportes.domain.model;

import java.time.ZoneId;
import java.util.List;

/** Lo que el modulo recibe de afuera para armar un resumen: la moneda base y la zona del usuario y sus movimientos. */
public record DatosDelResumen(String monedaBase, ZoneId zona, List<MovimientoDelResumen> movimientos) {
}
