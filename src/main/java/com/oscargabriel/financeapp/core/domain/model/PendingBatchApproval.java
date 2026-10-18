package com.oscargabriel.financeapp.core.domain.model;

import java.util.List;

/**
 * Lo que dejo la aprobacion de pendientes en lote (FIN-139), que no es todo o nada: los aprobados, ya CONFIRMED, y por
 * cada id que no se aprobo, sus errores. Las dos listas siguen el orden de la peticion.
 */
public record PendingBatchApproval(List<Transaction> approved, List<FailedApproval> failed) {
}
