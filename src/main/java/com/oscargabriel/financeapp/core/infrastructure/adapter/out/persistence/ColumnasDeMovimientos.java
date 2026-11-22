package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntFunction;

import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;

import com.oscargabriel.financeapp.core.domain.model.InstallmentRef;
import com.oscargabriel.financeapp.core.domain.model.OriginalAmount;
import com.oscargabriel.financeapp.core.domain.model.Transaction;

/**
 * Un arreglo por columna de finance.transactions, en el orden del lote y con null donde el movimiento no tiene el
 * dato: es el parametro de INSERTAR_VARIOS (FIN-288), que tiene los mismos 24 parametros para 1 fila que para 500.
 * amount_base no es parametro: el SQL repite amount.
 */
final class ColumnasDeMovimientos {

    private ColumnasDeMovimientos() {
    }

    static GenericExecuteSpec bindear(GenericExecuteSpec sentencia, List<Transaction> lote) {
        return sentencia
                .bind("id", columna(lote, Transaction::id, UUID[]::new))
                .bind("userId", columna(lote, Transaction::userId, UUID[]::new))
                .bind("accountId", columna(lote, Transaction::accountId, UUID[]::new))
                .bind("destinationAccountId", columna(lote, Transaction::destinationAccountId, UUID[]::new))
                .bind("categoryId", columna(lote, Transaction::categoryId, UUID[]::new))
                .bind("type", columna(lote, t -> t.type().name(), String[]::new))
                .bind("currencyCode", columna(lote, Transaction::currencyCode, String[]::new))
                .bind("description", columna(lote, Transaction::description, String[]::new))
                .bind("notes", columna(lote, Transaction::notes, String[]::new))
                .bind("status", columna(lote, t -> t.status().name(), String[]::new))
                .bind("origin", columna(lote, t -> t.origin().name(), String[]::new))
                .bind("originalCurrencyCode", columna(lote, t -> original(t, OriginalAmount::currencyCode),
                        String[]::new))
                .bind("amount", columna(lote, Transaction::amount, BigDecimal[]::new))
                .bind("installmentPrincipal", columna(lote, t -> cuota(t, InstallmentRef::principal),
                        BigDecimal[]::new))
                .bind("destinationAmount", columna(lote, Transaction::destinationAmount, BigDecimal[]::new))
                .bind("originalAmount", columna(lote, t -> original(t, OriginalAmount::amount), BigDecimal[]::new))
                .bind("occurredAt", columna(lote, t -> OffsetDateTime.ofInstant(t.occurredAt(), ZoneOffset.UTC),
                        OffsetDateTime[]::new))
                .bind("recurrenceId", columna(lote, Transaction::recurrenceId, UUID[]::new))
                .bind("installmentPurchaseId", columna(lote, t -> cuota(t, InstallmentRef::purchaseId),
                        UUID[]::new))
                .bind("groupId", columna(lote, Transaction::groupId, UUID[]::new))
                .bind("sharedByUserId", columna(lote, Transaction::sharedByUserId, UUID[]::new))
                .bind("shareId", columna(lote, Transaction::shareId, UUID[]::new))
                .bind("installmentNumber", columna(lote, t -> cuota(t, c -> (short) c.number()), Short[]::new))
                .bind("plannedInstallmentCount", columna(lote, t -> t.plannedInstallmentCount() == null
                        ? null
                        : t.plannedInstallmentCount().shortValue(), Short[]::new));
    }

    private static <T> T[] columna(List<Transaction> lote, Function<Transaction, T> campo, IntFunction<T[]> arreglo) {
        return lote.stream().map(campo).toArray(arreglo);
    }

    private static <T> T original(Transaction t, Function<OriginalAmount, T> campo) {
        return t.original() == null ? null : campo.apply(t.original());
    }

    private static <T> T cuota(Transaction t, Function<InstallmentRef, T> campo) {
        return t.installment() == null ? null : campo.apply(t.installment());
    }
}
