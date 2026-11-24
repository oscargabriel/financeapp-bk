package com.oscargabriel.financeapp.core.application.config;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * El limite de intentos fallidos de login por par correo e IP y por IP: cuantos fallos caben en
 * cada ventana y cuantas entradas se recuerdan como maximo (FIN-291, FIN-306).
 */
@Validated
@ConfigurationProperties("login.intentos")
public record IntentosDeLoginProperties(
        @Positive int maxFallos,
        @NotNull @DurationMin(nanos = 1) Duration ventana,
        @Positive int maxEntradas,
        @Positive int maxFallosIp,
        @NotNull @DurationMin(nanos = 1) Duration ventanaIp) {
}
