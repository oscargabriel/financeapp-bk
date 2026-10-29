package com.oscargabriel.financeapp.telegram.domain.port.in;

import java.util.Locale;
import java.util.UUID;

import reactor.core.publisher.Mono;

public interface ChatDesvinculadoPort {

    /**
     * El chat ya se desvinculo del usuario, desde la cuenta (FIN-148) o desde el bot (FIN-149): olvida su conversacion
     * de Telegram y le avisa en ese chat, en el idioma del usuario. Nunca termina en error: la desvinculacion ya esta
     * hecha.
     */
    Mono<Void> atender(UUID usuario, long chatId, Locale idioma);
}
