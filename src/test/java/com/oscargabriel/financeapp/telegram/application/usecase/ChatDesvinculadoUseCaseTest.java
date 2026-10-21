package com.oscargabriel.financeapp.telegram.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.telegram.domain.model.TecladoDelBot;
import com.oscargabriel.financeapp.telegram.domain.port.out.AsistenteDelBotPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.BotDeTelegramPort;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class ChatDesvinculadoUseCaseTest {

    private static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");
    private static final long CHAT = 777001L;

    @Mock
    private AsistenteDelBotPort asistente;

    @Mock
    private BotDeTelegramPort bot;

    @InjectMocks
    private ChatDesvinculadoUseCase useCase;

    @Test
    void olvidaLaConversacionYEnviaElAviso() {
        when(asistente.olvidarConversacion(USUARIO)).thenReturn(Mono.empty());
        when(bot.enviar(CHAT, ChatDesvinculadoUseCase.DESVINCULADO)).thenReturn(Mono.empty());

        StepVerifier.create(useCase.atender(USUARIO, CHAT)).verifyComplete();

        InOrder orden = inOrder(asistente, bot);
        orden.verify(asistente).olvidarConversacion(USUARIO);
        orden.verify(bot).enviar(CHAT, ChatDesvinculadoUseCase.DESVINCULADO);
        assertThat(ChatDesvinculadoUseCase.DESVINCULADO.texto()).isEqualTo(
                "Este chat se desvinculó de tu cuenta de FinanceApp. Para volver a vincularlo, escríbeme y comparte tu número.");
        assertThat(ChatDesvinculadoUseCase.DESVINCULADO.teclado()).isEqualTo(TecladoDelBot.NINGUNO);
    }

    @Test
    void unOlvidoFallidoNoImpideElAviso() {
        when(asistente.olvidarConversacion(USUARIO)).thenReturn(Mono.error(new IllegalStateException("base")));
        when(bot.enviar(CHAT, ChatDesvinculadoUseCase.DESVINCULADO)).thenReturn(Mono.empty());

        StepVerifier.create(useCase.atender(USUARIO, CHAT)).verifyComplete();

        verify(bot).enviar(CHAT, ChatDesvinculadoUseCase.DESVINCULADO);
    }

    @Test
    void unAvisoRechazadoTerminaSinError() {
        when(asistente.olvidarConversacion(USUARIO)).thenReturn(Mono.empty());
        when(bot.enviar(CHAT, ChatDesvinculadoUseCase.DESVINCULADO))
                .thenReturn(Mono.error(new IllegalStateException("telegram")));

        StepVerifier.create(useCase.atender(USUARIO, CHAT)).verifyComplete();
    }
}
