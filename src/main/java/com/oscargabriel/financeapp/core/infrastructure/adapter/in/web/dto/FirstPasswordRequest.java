package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import com.oscargabriel.financeapp.core.domain.model.FirstPasswordCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.MaxBytesUtf8;

/**
 * Cuerpo de POST /users/me/password (FIN-53): el ID token de Google que confirma la identidad y la
 * primera contrasena, con las reglas del alta.
 */
public record FirstPasswordRequest(

        @NotBlank(message = "error.validacion.token-google-obligatorio")
        String idToken,

        @NotBlank(message = "error.validacion.clave-nueva-obligatoria")
        @Pattern(regexp = Formatos.AL_MENOS_8, message = "error.validacion.clave-minimo-8")
        @MaxBytesUtf8(value = 72, message = "error.validacion.clave-maximo-72-bytes")
        String newPassword) {

    public FirstPasswordCommand toCommand() {
        return new FirstPasswordCommand(idToken, newPassword);
    }
}
