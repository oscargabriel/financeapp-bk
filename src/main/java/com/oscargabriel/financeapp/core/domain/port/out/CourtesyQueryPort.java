package com.oscargabriel.financeapp.core.domain.port.out;

import java.util.UUID;

import com.oscargabriel.financeapp.core.domain.model.Courtesy;

import reactor.core.publisher.Mono;

public interface CourtesyQueryPort {

    /** La cortesia del usuario, vencida o no; vacio si no tiene fila. La vigencia la decide el dominio. */
    Mono<Courtesy> findByUserId(UUID userId);
}
