package com.oscargabriel.financeapp.core.application.config;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;

@Validated
@ConfigurationProperties("spring.security.jwt")
public record SesionProperties(@NotNull @DurationMin(nanos = 1) Duration refreshExpiration) {
}
