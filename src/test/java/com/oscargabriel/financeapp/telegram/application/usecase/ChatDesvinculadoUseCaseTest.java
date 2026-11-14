package com.oscargabriel.financeapp.telegram.application.usecase;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Locale;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.oscargabriel.financeapp.compartido.support.TextosReales;
import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.TecladoDelBot;
import com.oscargabriel.financeapp.telegram.domain.port.out.AsistenteDelBotPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.BotDeTelegramPort;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class ChatDesvinculadoUseCaseTest {

    private static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");
    private static final long CHAT = 777001L;
    private static final Locale ES = Locale.of("es");
    private static final Locale EN = Locale.of("en");

    private static final RespuestaDelBot AVISO_ES = new RespuestaDelBot(
            "Este chat se desvinculó de tu cuenta de FinanceApp. Para volver a vincularlo, pide el enlace desde tu perfil en la web.",
            TecladoDelBot.NINGUNO);
    private static final RespuestaDelBot AVISO_EN = new RespuestaDelBot(
            "This chat was unlinked from your FinanceApp account. To link it again, request the link from your profile on the web.",
            TecladoDelBot.NINGUNO);

    @Mock
    private AsistenteDelBotPort asistente;

    @Mock
    private BotDeTelegramPort bot;

    private ChatDesvinculadoUseCase useCase() {
        return new ChatDesvinculadoUseCase(TextosReales.puerto(), asistente, bot);
    }

    @Test
    void olvidaLaConversacionYEnviaElAvisoEnEspanol() {
        when(asistente.olvidarConversacion(USUARIO)).thenReturn(Mono.empty());
        when(bot.enviar(CHAT, AVISO_ES)).thenReturn(Mono.empty());

        StepVerifier.create(useCase().atender(USUARIO, CHAT, ES)).verifyComplete();

        InOrder orden = inOrder(asistente, bot);
        orden.verify(asistente).olvidarConversacion(USUARIO);
        orden.verify(bot).enviar(CHAT, AVISO_ES);
    }

    @Test
    void enviaElAvisoEnInglesAUnUsuarioEnIngles() {
        when(asistente.olvidarConversacion(USUARIO)).thenReturn(Mono.empty());
        when(bot.enviar(CHAT, AVISO_EN)).thenReturn(Mono.empty());

        StepVerifier.create(useCase().atender(USUARIO, CHAT, EN)).verifyComplete();

        verify(bot).enviar(CHAT, AVISO_EN);
    }

    @Test
    void unOlvidoFallidoNoImpideElAviso() {
        when(asistente.olvidarConversacion(USUARIO)).thenReturn(Mono.error(new IllegalStateException("base")));
        when(bot.enviar(CHAT, AVISO_ES)).thenReturn(Mono.empty());

        StepVerifier.create(useCase().atender(USUARIO, CHAT, ES)).verifyComplete();

        verify(bot).enviar(CHAT, AVISO_ES);
    }

    @Test
    void unAvisoRechazadoTerminaSinError() {
        when(asistente.olvidarConversacion(USUARIO)).thenReturn(Mono.empty());
        when(bot.enviar(CHAT, AVISO_ES)).thenReturn(Mono.error(new IllegalStateException("telegram")));

        StepVerifier.create(useCase().atender(USUARIO, CHAT, ES)).verifyComplete();
    }
}
