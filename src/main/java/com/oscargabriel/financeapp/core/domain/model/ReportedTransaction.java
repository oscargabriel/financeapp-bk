package com.oscargabriel.financeapp.core.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Un movimiento tal como sale en el reporte: con el nombre de su categoria y con amountBase, el monto
 * en la moneda base del usuario que suman los totales. categoryId y categoryName van en null en las
 * transferencias. destinationAmount es lo que entro al destino de una transferencia entre monedas, en la
 * moneda del destino, y null en todo lo demas (FIN-63). originalAmount y originalCurrencyCode son lo que se
 * recibio de un movimiento que llego en otra moneda que la de su cuenta y se convirtio, y null en todo lo
 * demas; no suman en ningun total (FIN-98).
 */
public record ReportedTransaction(
        UUID id,
        TransactionType type,
        UUID accountId,
        String accountName,
        UUID destinationAccountId,
        UUID categoryId,
        String categoryName,
        BigDecimal amount,
        String currencyCode,
        BigDecimal amountBase,
        BigDecimal destinationAmount,
        BigDecimal originalAmount,
        String originalCurrencyCode,
        String description,
        String notes,
        Instant occurredAt,
        UUID recurrenceId,
        InstallmentRef installment) {

    /** Programado: confirmado con fecha posterior al instante dado (FA-106). */
    public boolean scheduledAt(Instant ahora) {
        return occurredAt.isAfter(ahora);
    }
}
