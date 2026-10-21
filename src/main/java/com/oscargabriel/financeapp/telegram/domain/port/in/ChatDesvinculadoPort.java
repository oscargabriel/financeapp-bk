package com.oscargabriel.financeapp.telegram.domain.port.in;

import java.util.UUID;

import reactor.core.publisher.Mono;

public interface ChatDesvinculadoPort {

    /**
     * El chat ya se desvinculo del usuario: olvida su conversacion de Telegram y le avisa en ese chat (FIN-148). Nunca
     * termina en error: la desvinculacion ya esta hecha.
     */
    Mono<Void> atender(UUID usuario, long chatId);
}
