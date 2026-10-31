package com.oscargabriel.financeapp.core.application.config;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;

@Validated
@ConfigurationProperties("tasas")
public record TasasProperties(@NotNull @DurationMin(nanos = 0) Duration reintentoTrasFallo) {
}
