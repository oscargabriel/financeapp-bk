package com.oscargabriel.financeapp.reportes.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Un ingreso o gasto confirmado del rango. montoBase es el monto en la moneda base del usuario, el que suman los
 * totales; monto y moneda son los de su cuenta.
 */
public record MovimientoDelResumen(
        Instant fecha,
        TipoDelResumen tipo,
        String descripcion,
        UUID categoriaId,
        String categoria,
        String cuenta,
        BigDecimal montoBase,
        BigDecimal monto,
        String moneda) {
}
