package com.oscargabriel.financeapp.core.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;

@Validated
@ConfigurationProperties("registro.admitidos")
public record AdmitidosProperties(@NotNull Boolean enabled) {
}
