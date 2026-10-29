package com.oscargabriel.financeapp.puente;

import java.util.Locale;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.core.domain.port.out.TelegramUnlinkPort;
import com.oscargabriel.financeapp.telegram.domain.port.in.ChatDesvinculadoPort;

import reactor.core.publisher.Mono;

/** Puente core → telegram (FIN-148): la cuenta desvinculo el chat, y el bot decide que hacer con eso. */
@Component
@AllArgsConstructor
public class TelegramUnlinkAdapter implements TelegramUnlinkPort {

    private final ChatDesvinculadoPort bot;

    @Override
    public Mono<Void> unlinked(UUID userId, long chatId, Language language) {
        return bot.atender(userId, chatId, Locale.of(language.code()));
    }
}
