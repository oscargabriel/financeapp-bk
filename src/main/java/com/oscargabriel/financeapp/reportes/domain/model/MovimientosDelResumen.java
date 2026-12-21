package com.oscargabriel.financeapp.reportes.domain.model;

import java.util.List;

/** La moneda base del reporte y los ingresos y gastos confirmados del rango solicitado. */
public record MovimientosDelResumen(String monedaBase, List<MovimientoDelResumen> movimientos) {
}
