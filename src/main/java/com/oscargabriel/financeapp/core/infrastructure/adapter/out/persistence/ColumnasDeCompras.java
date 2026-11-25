package com.oscargabriel.financeapp.core.infrastructure.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntFunction;

import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;

import com.oscargabriel.financeapp.core.domain.model.InstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.PendingInstallmentPurchase;

/**
 * Arreglos por columna para insertar compras en cuotas y convertir pendientes en cuota 1 con unnest en un numero fijo
 * de sentencias (FIN-307).
 */
final class ColumnasDeCompras {

    private ColumnasDeCompras() {
    }

    static GenericExecuteSpec bindearCompras(GenericExecuteSpec sentencia, List<InstallmentPurchase> compras) {
        return sentencia
                .bind("id", columna(compras, InstallmentPurchase::id, UUID[]::new))
                .bind("userId", columna(compras, InstallmentPurchase::userId, UUID[]::new))
                .bind("accountId", columna(compras, InstallmentPurchase::accountId, UUID[]::new))
                .bind("categoryId", columna(compras, InstallmentPurchase::categoryId, UUID[]::new))
                .bind("amount", columna(compras, InstallmentPurchase::amount, BigDecimal[]::new))
                .bind("currencyCode", columna(compras, InstallmentPurchase::currencyCode, String[]::new))
                .bind("description", columna(compras, InstallmentPurchase::description, String[]::new))
                .bind("purchaseDate", columna(compras, InstallmentPurchase::purchaseDate, LocalDate[]::new))
                .bind("installmentCount", columna(compras, c -> (short) c.installmentCount(), Short[]::new))
                .bind("monthlyInterestRate", columna(compras, InstallmentPurchase::monthlyInterestRate, BigDecimal[]::new));
    }

    static GenericExecuteSpec bindearConversiones(GenericExecuteSpec sentencia,
            List<PendingInstallmentPurchase> compras, UUID userId) {
        return sentencia
                .bind("userId", userId)
                .bind("id", columna(compras, c -> c.cuotaUno().id(), UUID[]::new))
                .bind("amount", columna(compras, c -> c.cuotaUno().amount(), BigDecimal[]::new))
                .bind("occurredAt", columna(compras,
                        c -> OffsetDateTime.ofInstant(c.cuotaUno().occurredAt(), ZoneOffset.UTC),
                        OffsetDateTime[]::new))
                .bind("purchaseId", columna(compras, c -> c.cuotaUno().installment().purchaseId(), UUID[]::new))
                .bind("principal", columna(compras, c -> c.cuotaUno().installment().principal(), BigDecimal[]::new))
                .bind("pendingAmount", columna(compras, c -> c.compra().amount(), BigDecimal[]::new))
                .bind("pendingOccurredAt", columna(compras,
                        c -> OffsetDateTime.ofInstant(c.occurredAtDelPendiente(), ZoneOffset.UTC),
                        OffsetDateTime[]::new))
                .bind("pendingCount", columna(compras, c -> (short) c.compra().installmentCount(), Short[]::new));
    }

    private static <E, T> T[] columna(List<E> lote, Function<E, T> campo, IntFunction<T[]> arreglo) {
        return lote.stream().map(campo).toArray(arreglo);
    }
}
