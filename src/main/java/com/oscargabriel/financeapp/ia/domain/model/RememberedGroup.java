package com.oscargabriel.financeapp.ia.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * El ultimo grupo que registro el asistente en un canal (FIN-269): sus ids en el orden del registro, que es el
 * numero que ve el usuario. Nunca llega al modelo.
 */
public record RememberedGroup(UUID groupId, List<UUID> transactionIds, Instant actualizado) {

    public RememberedGroup {
        transactionIds = List.copyOf(transactionIds);
    }
}
