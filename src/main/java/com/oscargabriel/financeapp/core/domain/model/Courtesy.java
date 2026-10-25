package com.oscargabriel.financeapp.core.domain.model;

import java.time.Instant;

/**
 * Acceso total asignado a mano a un usuario (FIN-31). endsAt es un instante exclusivo; nulo, sin fin.
 */
public record Courtesy(Instant endsAt) {

    public boolean activeAt(Instant ahora) {
        return endsAt == null || endsAt.isAfter(ahora);
    }
}
