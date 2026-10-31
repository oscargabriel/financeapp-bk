package com.oscargabriel.financeapp.core.domain.port.out;

import java.util.UUID;

import com.oscargabriel.financeapp.core.domain.model.StoredPlan;

import reactor.core.publisher.Mono;

public interface PlanQueryPort {

    /** El plan guardado del usuario, vencido o no; vacio si el usuario no existe. La vigencia la decide el dominio. */
    Mono<StoredPlan> findByUserId(UUID userId);
}
