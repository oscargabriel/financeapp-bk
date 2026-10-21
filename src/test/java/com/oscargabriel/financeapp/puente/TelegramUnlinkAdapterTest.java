package com.oscargabriel.financeapp.puente;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.telegram.domain.port.in.ChatDesvinculadoPort;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class TelegramUnlinkAdapterTest {

    private static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");
    private static final long CHAT = 777001L;

    @Mock
    private ChatDesvinculadoPort bot;

    @InjectMocks
    private TelegramUnlinkAdapter puente;

    @Test
    void pasaElUsuarioYElChatAlBot() {
        when(bot.atender(USUARIO, CHAT)).thenReturn(Mono.empty());

        StepVerifier.create(puente.unlinked(USUARIO, CHAT)).verifyComplete();

        verify(bot).atender(USUARIO, CHAT);
    }
}
