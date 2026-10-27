package com.oscargabriel.financeapp.ia.application.config;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;

@Validated
@ConfigurationProperties("asistente.conversacion")
public record ConversacionProperties(@NotNull @DurationMin(nanos = 1) Duration vence) {
}
