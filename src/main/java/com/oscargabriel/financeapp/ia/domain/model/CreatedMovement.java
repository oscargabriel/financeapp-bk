package com.oscargabriel.financeapp.ia.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * El movimiento que registro el asistente, con las cuentas y la categoria por nombre (FA-148). number es su posicion
 * en el mensaje, desde 1 y con el «Otros» de un recibo ya contado: lo pone el asistente para que todo consumidor
 * numere igual (FIN-267).
 */
public record CreatedMovement(
        int number,
        UUID id,
        TransactionType type,
        String status,
        BigDecimal amount,
        String currencyCode,
        String description,
        Instant occurredAt,
        String account,
        String destinationAccount,
        String category,
        Integer plannedInstallmentCount) {
}
