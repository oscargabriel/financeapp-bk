package com.oscargabriel.financeapp.ia.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Un pendiente del grupo recordado, con las cuentas y la categoria por nombre (FIN-269). tarjeta dice si su cuenta
 * es de credito.
 */
public record GroupPending(UUID id, TransactionType type, BigDecimal amount, String currencyCode, String description,
        Instant occurredAt, String account, boolean tarjeta, String destinationAccount, String category,
        Integer plannedInstallmentCount) {
}
