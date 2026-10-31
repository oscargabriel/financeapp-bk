package com.oscargabriel.financeapp.reportes.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * El resumen de un rango: totales, categorias por tipo y detalle (FIN-209, design.md, decision 2). Las categorias
 * se agrupan por id y no por nombre, como totalsByCategory del reporte del core: dos categorias con el mismo nombre
 * son dos filas.
 */
public record ResumenGeneral(
        LocalDate desde,
        LocalDate hasta,
        String moneda,
        ZoneId zona,
        BigDecimal ingresos,
        BigDecimal gastos,
        BigDecimal neto,
        int cantidad,
        List<CategoriaDelResumen> categoriasDeIngreso,
        List<CategoriaDelResumen> categoriasDeGasto,
        List<MovimientoDelResumen> movimientos,
        SerieDelResumen serie) {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private static final Comparator<CategoriaDelResumen> MAYOR_PRIMERO =
            Comparator.comparing(CategoriaDelResumen::total, Comparator.reverseOrder())
                    .thenComparing(CategoriaDelResumen::nombre);

    public static ResumenGeneral de(LocalDate desde, LocalDate hasta, DatosDelResumen datos) {
        List<MovimientoDelResumen> movimientos = datos.movimientos().stream()
                .sorted(Comparator.comparing(MovimientoDelResumen::fecha, Comparator.reverseOrder()))
                .toList();
        BigDecimal ingresos = suma(movimientos, TipoDelResumen.INGRESO);
        BigDecimal gastos = suma(movimientos, TipoDelResumen.GASTO);
        return new ResumenGeneral(desde, hasta, datos.monedaBase(), datos.zona(), ingresos, gastos,
                ingresos.subtract(gastos), movimientos.size(),
                categorias(movimientos, TipoDelResumen.INGRESO, ingresos),
                categorias(movimientos, TipoDelResumen.GASTO, gastos), movimientos,
                SerieDelResumen.de(desde, hasta, datos.zona(), movimientos));
    }

    public boolean vacio() {
        return movimientos.isEmpty();
    }

    private static BigDecimal suma(List<MovimientoDelResumen> movimientos, TipoDelResumen tipo) {
        return movimientos.stream()
                .filter(m -> m.tipo() == tipo)
                .map(MovimientoDelResumen::montoBase)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<CategoriaDelResumen> categorias(List<MovimientoDelResumen> movimientos, TipoDelResumen tipo,
            BigDecimal totalDelTipo) {
        if (totalDelTipo.signum() == 0) {
            return List.of();
        }
        Map<UUID, List<MovimientoDelResumen>> porCategoria = movimientos.stream()
                .filter(m -> m.tipo() == tipo)
                .collect(Collectors.groupingBy(MovimientoDelResumen::categoriaId, LinkedHashMap::new,
                        Collectors.toList()));
        return porCategoria.values().stream()
                .map(lista -> {
                    BigDecimal total = suma(lista, tipo);
                    return new CategoriaDelResumen(lista.getFirst().categoria(), total,
                            total.multiply(CIEN).divide(totalDelTipo, 1, RoundingMode.HALF_UP), lista.size());
                })
                .sorted(MAYOR_PRIMERO)
                .toList();
    }
}
