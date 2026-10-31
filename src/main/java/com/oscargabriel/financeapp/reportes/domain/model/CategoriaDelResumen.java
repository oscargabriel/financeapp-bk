package com.oscargabriel.financeapp.reportes.domain.model;

import java.math.BigDecimal;

/** El total de una categoria dentro de su tipo, con su porcentaje de ese tipo a un decimal. */
public record CategoriaDelResumen(String nombre, BigDecimal total, BigDecimal porcentaje, long cantidad) {
}
