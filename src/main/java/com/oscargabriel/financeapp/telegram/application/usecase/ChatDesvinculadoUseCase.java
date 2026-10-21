package com.oscargabriel.financeapp.telegram.application.usecase;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.telegram.domain.model.RespuestaDelBot;
import com.oscargabriel.financeapp.telegram.domain.model.TecladoDelBot;
import com.oscargabriel.financeapp.telegram.domain.port.in.ChatDesvinculadoPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.AsistenteDelBotPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.BotDeTelegramPort;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

/**
 * Lo que pasa cuando un chat se desvincula, desde la cuenta (FIN-148) o con el boton Desvincular del bot (FIN-149); la
 * liberacion del chat al vincularlo a otro usuario no pasa por aqui. El boton de compartir el contacto no va en el
 * aviso: sin celular no vincularia, y el mensaje siguiente ya lo ofrece (SIN_VINCULAR).
 */
@Service
@AllArgsConstructor
@Slf4j
public class ChatDesvinculadoUseCase implements ChatDesvinculadoPort {

    static final RespuestaDelBot DESVINCULADO = new RespuestaDelBot(
            "Este chat se desvinculó de tu cuenta de FinanceApp. Para volver a vincularlo, escríbeme y comparte tu número.",
            TecladoDelBot.NINGUNO);

    private final AsistenteDelBotPort asistente;
    private final BotDeTelegramPort bot;

    @Override
    public Mono<Void> atender(UUID usuario, long chatId) {
        return Mono.defer(() -> asistente.olvidarConversacion(usuario))
                .onErrorResume(error -> fallo("olvidar la conversacion", error))
                .then(Mono.defer(() -> bot.enviar(chatId, DESVINCULADO)))
                .onErrorResume(error -> fallo("avisar en el chat", error));
    }

    /** Solo el tipo: el mensaje de un error de la Bot API podria llevar la URL con el token. */
    private static Mono<Void> fallo(String paso, Throwable error) {
        log.warn("No se pudo {} al desvincular el chat de Telegram: {}", paso, error.getClass().getSimpleName());
        return Mono.empty();
    }
}
