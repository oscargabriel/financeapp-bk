package com.oscargabriel.financeapp.reportes.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Los ingresos y gastos del rango por periodo, del mas antiguo al mas reciente (FIN-210, design.md, decision 1). Todo
 * periodo del rango tiene su punto, en cero si no tiene movimientos, y el primero y el ultimo se recortan a desde y
 * hasta. Cada movimiento se ubica por su dia en la zona del usuario, en una sola pasada: el rango no tiene tope y un
 * recorrido por periodo creceria con periodos por movimientos.
 */
public record SerieDelResumen(AgrupacionDelResumen agrupacion, List<PeriodoDelResumen> periodos) {

    public static SerieDelResumen de(LocalDate desde, LocalDate hasta, ZoneId zona,
            List<MovimientoDelResumen> movimientos) {
        AgrupacionDelResumen agrupacion = AgrupacionDelResumen.para(desde, hasta);
        List<LocalDate> inicios = new ArrayList<>();
        List<LocalDate> fines = new ArrayList<>();
        for (LocalDate inicio = desde; !inicio.isAfter(hasta); ) {
            LocalDate natural = agrupacion.finDelPeriodo(inicio);
            LocalDate fin = natural.isAfter(hasta) ? hasta : natural;
            inicios.add(inicio);
            fines.add(fin);
            inicio = fin.plusDays(1);
        }
        long[] diasDeInicio = inicios.stream().mapToLong(LocalDate::toEpochDay).toArray();
        BigDecimal[] ingresos = new BigDecimal[diasDeInicio.length];
        BigDecimal[] gastos = new BigDecimal[diasDeInicio.length];
        Arrays.fill(ingresos, BigDecimal.ZERO);
        Arrays.fill(gastos, BigDecimal.ZERO);
        for (MovimientoDelResumen m : movimientos) {
            long dia = m.fecha().atZone(zona).toLocalDate().toEpochDay();
            if (dia < desde.toEpochDay() || dia > hasta.toEpochDay()) {
                continue;
            }
            int indice = Arrays.binarySearch(diasDeInicio, dia);
            if (indice < 0) {
                indice = -indice - 2;
            }
            BigDecimal[] destino = m.tipo() == TipoDelResumen.INGRESO ? ingresos : gastos;
            destino[indice] = destino[indice].add(m.montoBase());
        }
        List<PeriodoDelResumen> periodos = new ArrayList<>(diasDeInicio.length);
        for (int i = 0; i < diasDeInicio.length; i++) {
            periodos.add(new PeriodoDelResumen(inicios.get(i), fines.get(i), ingresos[i], gastos[i]));
        }
        return new SerieDelResumen(agrupacion, List.copyOf(periodos));
    }
}
