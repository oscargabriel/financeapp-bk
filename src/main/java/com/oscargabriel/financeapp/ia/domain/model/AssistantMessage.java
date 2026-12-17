package com.oscargabriel.financeapp.ia.domain.model;

import java.util.List;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;

/**
 * Lo que el usuario le manda al asistente: un texto, archivos o los dos (FIN-57, FIN-113). texto es null cuando no
 * viene, nunca en blanco: el adapter de entrada decide antes que un blanco junto a un archivo es ausencia. Los archivos
 * van en el orden en que llegaron.
 */
public record AssistantMessage(String texto, List<AssistantFile> archivos) {

    public static final int MAX_TEXTO = 1000;

    public static final int TOPE_TOTAL_BYTES = 10 * 1024 * 1024;

    /** La publica GET /assistant/limits (FIN-114). Los mensajes de error dicen "un audio" sin citarla. */
    public static final int MAX_AUDIOS = 1;

    public AssistantMessage {
        archivos = archivos == null ? List.of() : List.copyOf(archivos);
        if (texto == null && archivos.isEmpty()) {
            throw new ArgumentoInvalidoException("error.asistente.mensaje-vacio");
        }
        if (texto != null && texto.isBlank()) {
            throw new ArgumentoInvalidoException("error.asistente.texto-en-blanco");
        }
        if (texto != null && texto.length() > MAX_TEXTO) {
            throw new ArgumentoInvalidoException("error.asistente.mensaje-max-1000");
        }
        if (archivos.stream().filter(archivo -> archivo.tipo().esAudio()).count() > MAX_AUDIOS) {
            throw new ArgumentoInvalidoException("error.asistente.audio-repetido");
        }
        if (archivos.stream().mapToLong(AssistantFile::tamano).sum() > TOPE_TOTAL_BYTES) {
            throw new ArgumentoInvalidoException("error.asistente.total-bytes", TOPE_TOTAL_BYTES);
        }
    }

    public static AssistantMessage deTexto(String texto) {
        return new AssistantMessage(texto, List.of());
    }
}
