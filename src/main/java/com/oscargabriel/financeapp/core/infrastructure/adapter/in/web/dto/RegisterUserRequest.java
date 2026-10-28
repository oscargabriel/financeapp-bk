package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.core.domain.model.RegistrationCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.MaxBytesUtf8;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ZonaIana;

/**
 * Cuerpo del alta. baseCurrencyCode y timezone son opcionales: el caso de uso los completa con el
 * mismo valor que finance.users declara como DEFAULT.
 *
 * Aqui va el formato; que la moneda exista y que el correo no este registrado lo decide el caso de uso.
 */
public record RegisterUserRequest(

        @NotBlank(message = "error.validacion.correo-obligatorio")
        @Size(max = 255, message = "error.validacion.correo-formato")
        @Pattern(regexp = Formatos.EMAIL, message = "error.validacion.correo-formato")
        String email,

        @NotBlank(message = "error.validacion.clave-obligatoria")
        @Pattern(regexp = Formatos.AL_MENOS_8, message = "error.validacion.clave-minimo-8")
        @MaxBytesUtf8(value = 72, message = "error.validacion.clave-maximo-72-bytes")
        String password,

        @NotBlank(message = "error.validacion.nombre-obligatorio")
        @Size(max = 100, message = "error.validacion.nombre-max-100")
        String firstName,

        @Size(max = 100, message = "error.validacion.apellido-max-100")
        String lastName,

        @Pattern(regexp = Formatos.CODIGO_MONEDA, message = "error.validacion.moneda-formato")
        String baseCurrencyCode,

        @ZonaIana
        String timezone,

        @Pattern(regexp = Formatos.CELULAR, message = Formatos.MENSAJE_CELULAR)
        String phone) {

    public RegistrationCommand toCommand(Language language) {
        return new RegistrationCommand(
                email, password, firstName, lastName, baseCurrencyCode, timezone, phone, language);
    }
}
