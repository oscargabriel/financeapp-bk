package com.oscargabriel.financeapp.core.domain.port.out;

import java.util.UUID;

import com.oscargabriel.financeapp.core.domain.model.Language;

import reactor.core.publisher.Mono;

public interface TelegramUnlinkPort {

    /**
     * El chat ya se limpio de la cuenta: avisa en ese chat, en el idioma del perfil guardado, y olvida la
     * conversacion de Telegram (FIN-148).
     */
    Mono<Void> unlinked(UUID userId, long chatId, Language language);
}
