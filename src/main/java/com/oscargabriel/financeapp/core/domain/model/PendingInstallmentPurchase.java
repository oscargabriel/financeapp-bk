package com.oscargabriel.financeapp.core.domain.model;

import java.time.Instant;
import java.util.List;

/**
 * La compra que nace al aprobar un gasto pendiente con cuotas planeadas (FIN-266): la compra, la cuota 1, que es el
 * pendiente mismo con su id ya convertido, y las demas cuotas, nuevas. {@code occurredAtDelPendiente} es la fecha que
 * tenia el pendiente al leerlo: la conversion solo se escribe si sigue siendo esa (un PATCH en medio la invalida).
 */
public record PendingInstallmentPurchase(InstallmentPurchase compra, Transaction cuotaUno, List<Transaction> demas,
        Instant occurredAtDelPendiente) {
}
