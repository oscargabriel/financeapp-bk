package com.oscargabriel.financeapp.core.domain.port.out;

import java.time.Instant;
import java.util.UUID;

import reactor.core.publisher.Mono;

public interface TelegramLinkRequestPort {

    /**
     * El pedido de vinculacion del usuario, que reemplaza al anterior: un usuario tiene uno solo y el
     * hash viejo deja de existir. El bot lo abre y lo consume (FIN-206, decisiones 1 y 4).
     */
    Mono<Void> save(UUID userId, String tokenHash, Instant expiresAt);
}
