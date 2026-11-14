package com.oscargabriel.financeapp.telegram.application.usecase;

import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.telegram.domain.port.in.ChatDesvinculadoPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.AsistenteDelBotPort;
import com.oscargabriel.financeapp.telegram.domain.port.out.BotDeTelegramPort;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

/**
 * Lo que pasa cuando un chat se desvincula, desde la cuenta (FIN-148), con el boton Desvincular del bot (FIN-149) o
 * porque su numero o su chat se vinculo en otra cuenta (FIN-206): olvida la conversacion y avisa en el chat. El aviso
 * no lleva boton: el contacto solo vincula con un enlace, que se pide en la web.
 */
@Service
@AllArgsConstructor
@Slf4j
public class ChatDesvinculadoUseCase implements ChatDesvinculadoPort {

    private final TextoTraducidoPort textos;
    private final AsistenteDelBotPort asistente;
    private final BotDeTelegramPort bot;

    @Override
    public Mono<Void> atender(UUID usuario, long chatId, Locale idioma) {
        return Mono.defer(() -> asistente.olvidarConversacion(usuario))
                .onErrorResume(error -> fallo("olvidar la conversacion", error))
                .then(Mono.defer(() -> bot.enviar(chatId, new TextosDelBot(textos, idioma).desvinculado())))
                .onErrorResume(error -> fallo("avisar en el chat", error));
    }

    /** Solo el tipo: el mensaje de un error de la Bot API podria llevar la URL con el token. */
    private static Mono<Void> fallo(String paso, Throwable error) {
        log.warn("No se pudo {} al desvincular el chat de Telegram: {}", paso, error.getClass().getSimpleName());
        return Mono.empty();
    }
}
