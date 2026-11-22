package com.oscargabriel.financeapp.core.application.config;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * El enlace que abre la vinculacion de Telegram (FIN-206, decision 10): el usuario del bot que lo
 * recibe, sin la arroba, y cuanto dura el pedido.
 */
@Validated
@ConfigurationProperties("telegram.enlace")
public record EnlaceDeTelegramProperties(
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_]{5,32}$") String botUsername,
        @NotNull @DurationMin(nanos = 1) Duration vigencia) {
}
