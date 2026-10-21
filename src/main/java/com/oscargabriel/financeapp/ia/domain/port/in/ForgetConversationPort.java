package com.oscargabriel.financeapp.ia.domain.port.in;

import java.util.UUID;

import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;

import reactor.core.publisher.Mono;

public interface ForgetConversationPort {

    /** Borra la conversacion del usuario en ese canal, si la hay; la de los otros canales sigue (FIN-148). */
    Mono<Void> forget(UUID userId, AssistantChannel canal);
}
