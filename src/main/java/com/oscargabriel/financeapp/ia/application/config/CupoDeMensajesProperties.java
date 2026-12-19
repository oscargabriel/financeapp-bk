package com.oscargabriel.financeapp.ia.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Positive;

@Validated
@ConfigurationProperties("asistente")
public record CupoDeMensajesProperties(
        @Positive int mensajesPorMinuto,
        @Positive int mensajesPor24Horas,
        @Positive int cupoMaxEntradas) {
}
