package com.oscargabriel.financeapp.core.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Un movimiento ya validado. destinationAccountId solo en TRANSFER y categoryId solo en EXPENSE e
 * INCOME, como exige ck_transactions_shape. origin no cambia en toda su vida. recurrenceId e installment
 * dicen si es ocurrencia de una serie (FA-107) o cuota de una compra (FA-108); no los elige el cliente.
 * amount esta siempre en currencyCode, la moneda de la cuenta origen. destinationAmount, solo en una
 * transferencia entre monedas distintas, es lo que entra al destino en su moneda; original, lo que llego
 * antes de convertirse (FA-51). groupId reune los que una misma peticion dejo pendientes, que se confirman o se
 * descartan juntos (FIN-58); se conserva al confirmar y es null en lo que entro confirmado.
 * sharedByUserId es quien compartio el movimiento con el usuario, y shareId la parte de la que sale (FIN-66): un
 * pendiente compartido puede no tener cuenta ni categoria hasta aprobarse. plannedInstallmentCount es el numero de
 * cuotas de un gasto pendiente (2 a 48), o null: aprobarlo lo convierte en la cuota 1 de una compra (FIN-266).
 */
public record Transaction(
        UUID id,
        UUID userId,
        TransactionType type,
        UUID accountId,
        UUID destinationAccountId,
        UUID categoryId,
        BigDecimal amount,
        String currencyCode,
        String description,
        String notes,
        Instant occurredAt,
        TransactionStatus status,
        TransactionOrigin origin,
        UUID recurrenceId,
        InstallmentRef installment,
        BigDecimal destinationAmount,
        OriginalAmount original,
        UUID groupId,
        UUID sharedByUserId,
        UUID shareId,
        Integer plannedInstallmentCount) {

    /** Con fecha posterior al instante dado: no cuenta en saldos ni reportes hasta entonces (FA-106). */
    public boolean scheduledAt(Instant ahora) {
        return occurredAt.isAfter(ahora);
    }

    /** Lo compartio otra persona y sigue sin aprobar: solo se aprueba o se rechaza (FIN-66). */
    public boolean pendingShared() {
        return status == TransactionStatus.PENDING && sharedByUserId != null;
    }
}
