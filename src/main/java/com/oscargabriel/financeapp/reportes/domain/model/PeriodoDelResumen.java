package com.oscargabriel.financeapp.reportes.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Un punto de la grafica: los ingresos y gastos en la moneda base de los dias de inicio a fin, ambos incluidos. */
public record PeriodoDelResumen(LocalDate inicio, LocalDate fin, BigDecimal ingresos, BigDecimal gastos) {
}
