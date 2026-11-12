package com.oscargabriel.financeapp.core.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * La sesion de un refresh que se acaba de usar: de quien es, a que familia pertenece, con que version
 * y cuando termina.
 */
public record RotatedSession(UUID userId, UUID familyId, long tokenVersion, Instant expiresAt) {
}
