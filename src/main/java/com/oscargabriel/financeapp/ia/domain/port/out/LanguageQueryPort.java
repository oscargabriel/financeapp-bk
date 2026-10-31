package com.oscargabriel.financeapp.ia.domain.port.out;

import java.util.Locale;
import java.util.UUID;

import reactor.core.publisher.Mono;

/** El idioma guardado del usuario, en el que el asistente le responde. */
public interface LanguageQueryPort {

    /** {@code es} o {@code en}; vacio si el usuario no existe. */
    Mono<Locale> findLanguage(UUID userId);
}
