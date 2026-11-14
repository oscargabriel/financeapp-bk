package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntFunction;

import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;

import com.oscargabriel.financeapp.core.domain.model.ExpenseShare;

/** Un arreglo por columna de finance.expense_shares, en el orden del lote: el parametro de INSERTAR_PARTES (FIN-288). */
final class ColumnasDePartes {

    private ColumnasDePartes() {
    }

    static GenericExecuteSpec bindear(GenericExecuteSpec sentencia, List<ExpenseShare> lote) {
        return sentencia
                .bind("id", columna(lote, ExpenseShare::id, UUID[]::new))
                .bind("sourceTransactionId", columna(lote, ExpenseShare::sourceTransactionId, UUID[]::new))
                .bind("payerId", columna(lote, ExpenseShare::payerId, UUID[]::new))
                .bind("debtorId", columna(lote, ExpenseShare::debtorId, UUID[]::new))
                .bind("amount", columna(lote, ExpenseShare::amount, BigDecimal[]::new))
                .bind("currencyCode", columna(lote, ExpenseShare::currencyCode, String[]::new))
                .bind("description", columna(lote, ExpenseShare::description, String[]::new))
                .bind("status", columna(lote, p -> p.status().name(), String[]::new))
                .bind("occurredAt", columna(lote, p -> OffsetDateTime.ofInstant(p.occurredAt(), ZoneOffset.UTC),
                        OffsetDateTime[]::new));
    }

    private static <T> T[] columna(List<ExpenseShare> lote, Function<ExpenseShare, T> campo,
            IntFunction<T[]> arreglo) {
        return lote.stream().map(campo).toArray(arreglo);
    }
}
