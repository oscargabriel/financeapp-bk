package com.oscargabriel.financeapp.core.domain.model;

import java.time.Instant;

/**
 * El plan guardado en el usuario (FIN-176), con su fin. endsAt es un instante exclusivo; nulo, sin fin. Un
 * plan vencido no se borra: effectiveAt lo resuelve como FREE.
 */
public record StoredPlan(Plan plan, Instant endsAt) {

    public Plan effectiveAt(Instant ahora) {
        return endsAt == null || endsAt.isAfter(ahora) ? plan : Plan.FREE;
    }
}
