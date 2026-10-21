package com.oscargabriel.financeapp.ia.application.usecase;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.ia.domain.model.AssistantChannel;
import com.oscargabriel.financeapp.ia.domain.port.out.ConversationPort;
import com.oscargabriel.financeapp.ia.support.AsistenteMother;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class ForgetConversationUseCaseTest {

    @Mock
    private ConversationPort conversaciones;

    @Test
    void borraLaConversacionDeEseCanal() {
        when(conversaciones.delete(AsistenteMother.USER_ID, AssistantChannel.TELEGRAM)).thenReturn(Mono.empty());

        StepVerifier.create(new ForgetConversationUseCase(conversaciones)
                        .forget(AsistenteMother.USER_ID, AssistantChannel.TELEGRAM))
                .verifyComplete();

        verify(conversaciones).delete(AsistenteMother.USER_ID, AssistantChannel.TELEGRAM);
    }
}
