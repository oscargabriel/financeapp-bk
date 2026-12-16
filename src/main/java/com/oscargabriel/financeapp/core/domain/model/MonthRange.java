package com.oscargabriel.financeapp.core.domain.model;

import java.time.YearMonth;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

/** Rango de meses cerrado por ambos extremos. */
public record MonthRange(YearMonth from, YearMonth to) {

    public static final YearMonth MES_MINIMO = YearMonth.of(2000, 1);
    private static final int MESES_POR_DEFECTO = 12;

    public MonthRange {
        if (from.isAfter(to)) {
            throw new ArgumentoInvalidoException("error.rango.mes-inicial-posterior", from, to);
        }
        if (from.isBefore(MES_MINIMO)) {
            throw new ArgumentoInvalidoException("error.rango.mes-inicial-minimo", from, MES_MINIMO);
        }
    }

    /**
     * Completa los extremos que el cliente no envio. Sin ninguno de los dos, la ventana por
     * defecto son los doce meses que terminan en el mes actual; con solo uno, el otro se deduce
     * de ese mismo ancho o del mes actual (acotado al minimo cuando solo llega to cercano).
     */
    public static MonthRange resolve(YearMonth from, YearMonth to, YearMonth currentMonth) {
        YearMonth fin = to != null ? to : currentMonth;
        YearMonth inicio;
        if (from != null) {
            inicio = from;
        } else {
            YearMonth deducido = fin.minusMonths(MESES_POR_DEFECTO - 1L);
            inicio = deducido.isBefore(MES_MINIMO) ? MES_MINIMO : deducido;
        }
        return new MonthRange(inicio, fin);
    }
}
