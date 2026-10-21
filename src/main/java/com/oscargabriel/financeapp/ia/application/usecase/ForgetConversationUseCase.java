package com.oscargabriel.financeapp.ia.application.usecase;

import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;
import com.oscargabriel.financeapp.ia.domain.port.in.ForgetConversationPort;
import com.oscargabriel.financeapp.ia.domain.port.out.ConversationPort;

import reactor.core.publisher.Mono;

/** Lo usa el bot al desvincularse un chat (FIN-148): no es una operacion del endpoint del asistente. */
@Service
@AllArgsConstructor
public class ForgetConversationUseCase implements ForgetConversationPort {

    private final ConversationPort conversaciones;

    @Override
    public Mono<Void> forget(UUID userId, AssistantChannel canal) {
        return conversaciones.delete(userId, canal);
    }
}
