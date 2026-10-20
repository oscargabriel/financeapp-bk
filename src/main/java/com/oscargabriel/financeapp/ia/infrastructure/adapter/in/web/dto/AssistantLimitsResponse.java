package com.oscargabriel.financeapp.ia.infrastructure.adapter.in.web.dto;

import java.util.Arrays;
import java.util.List;

import com.oscargabriel.financeapp.ia.domain.model.AssistantFile;
import com.oscargabriel.financeapp.ia.domain.model.AssistantFileType;
import com.oscargabriel.financeapp.ia.domain.model.AssistantMessage;

/**
 * Los limites del multipart del chat web (FIN-114), tomados de las mismas constantes y del mismo maxImagenes con los
 * que valida LectorDeMensajeMultipart: lo publicado y lo rechazado no se pueden separar.
 */
public record AssistantLimitsResponse(
        int maxImages,
        int maxAudios,
        int maxFileBytes,
        int maxTotalBytes,
        int maxTextLength,
        List<String> imageTypes,
        List<String> audioTypes) {

    public static AssistantLimitsResponse con(int maxImagenes) {
        return new AssistantLimitsResponse(maxImagenes, AssistantMessage.MAX_AUDIOS, AssistantFile.TOPE_BYTES,
                AssistantMessage.TOPE_TOTAL_BYTES, AssistantMessageRequest.TOPE, mimes(false), mimes(true));
    }

    private static List<String> mimes(boolean audio) {
        return Arrays.stream(AssistantFileType.values())
                .filter(tipo -> tipo.esAudio() == audio)
                .map(AssistantFileType::mime)
                .toList();
    }
}
