package com.oscargabriel.financeapp.ia.domain.port.out;

import java.util.UUID;

import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;
import com.oscargabriel.financeapp.ia.domain.model.AssistantConversation;

import reactor.core.publisher.Mono;

/** La conversacion de una aclaracion, a lo sumo una por usuario y canal (FIN-136). El vencimiento no lo mira. */
public interface ConversationPort {

    /** Vacio si el usuario no tiene conversacion en ese canal. */
    Mono<AssistantConversation> find(UUID userId, AssistantChannel canal);

    /** Reemplaza la que hubiera en ese canal. */
    Mono<Void> save(UUID userId, AssistantChannel canal, AssistantConversation conversacion);

    Mono<Void> delete(UUID userId, AssistantChannel canal);
}
