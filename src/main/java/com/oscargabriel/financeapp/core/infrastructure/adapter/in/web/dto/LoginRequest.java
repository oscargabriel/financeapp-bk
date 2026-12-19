package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.LoginCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.MaxBytesUtf8;

/**
 * Un campo ausente es un error de forma, no un intento fallido: reportarlo como 400 no revela nada
 * sobre el usuario, y un 401 dejaria al cliente adivinando por que no entra.
 */
public record LoginRequest(

        @NotBlank(message = "error.validacion.correo-obligatorio")
        @Size(max = 255, message = "error.validacion.correo-formato")
        String email,

        @NotBlank(message = "error.validacion.clave-obligatoria")
        @MaxBytesUtf8(value = 72, message = "error.validacion.clave-maximo-72-bytes")
        String password) {

    public LoginCommand toCommand(String clientIp) {
        return new LoginCommand(email, password, clientIp);
    }
}
