package com.oscargabriel.financeapp.ia.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * La correccion de un pendiente, con el mismo sentido que un parche (FIN-269): un campo en null no cambia. occurredAt
 * es un instante con offset, y plannedInstallmentCount 1 devuelve el gasto a una sola cuota.
 */
public record PendingCorrection(UUID transactionId, UUID accountId, UUID categoryId, BigDecimal amount,
        String description, String occurredAt, Integer plannedInstallmentCount) {

    /** Sin ningun campo que cambiar: no hay nada que escribir. */
    public boolean sinCampos() {
        return accountId == null && categoryId == null && amount == null && description == null && occurredAt == null
                && plannedInstallmentCount == null;
    }
}
