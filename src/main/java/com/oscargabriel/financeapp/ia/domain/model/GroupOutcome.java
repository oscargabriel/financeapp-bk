package com.oscargabriel.financeapp.ia.domain.model;

import java.util.List;

/** Lo que dejo aplicar los cambios del grupo (FIN-270): los pendientes que el core no pudo confirmar y por que. */
public record GroupOutcome(List<FailedConfirmation> failed) {
}
