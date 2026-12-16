package com.oscargabriel.financeapp.core.domain.model;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

/**
 * Rango de dias cerrado por ambos extremos, en la zona del usuario, y los filtros opcionales. Un
 * conjunto vacio significa "sin filtro", no "nada". Una cuenta filtra por origen o por destino.
 */
public record TransactionReportFilter(
        LocalDate from,
        LocalDate to,
        Set<UUID> categoryIds,
        Set<UUID> accountIds,
        Set<TransactionType> types) {

    public static final LocalDate FECHA_MINIMA = LocalDate.of(2000, 1, 1);

    public TransactionReportFilter {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (from.isAfter(to)) {
            throw new ArgumentoInvalidoException("error.reporte.fecha-inicial-posterior", from, to);
        }
        if (from.isBefore(FECHA_MINIMA)) {
            throw new ArgumentoInvalidoException("error.reporte.fecha-inicial-minima", from, FECHA_MINIMA);
        }
        categoryIds = categoryIds == null ? Set.of() : Set.copyOf(categoryIds);
        accountIds = accountIds == null ? Set.of() : Set.copyOf(accountIds);
        types = types == null ? Set.of() : Set.copyOf(types);
    }

    /** Los tipos que el reporte totaliza, en el orden del enum: todos cuando no hay filtro de tipo. */
    public Set<TransactionType> typesToReport() {
        return types.isEmpty() ? EnumSet.allOf(TransactionType.class) : EnumSet.copyOf(types);
    }
}
