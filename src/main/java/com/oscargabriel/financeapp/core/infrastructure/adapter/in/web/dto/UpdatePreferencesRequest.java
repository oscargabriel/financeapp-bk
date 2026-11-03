package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.util.stream.Stream;

import jakarta.validation.constraints.Pattern;

import com.oscargabriel.financeapp.core.domain.model.UpdatePreferencesCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;

/** El parche de PATCH /users/me/preferences: todo opcional, y null es "no cambia". */
public record UpdatePreferencesRequest(

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.idioma-en-blanco")
        @Pattern(regexp = Formatos.IDIOMA, message = "error.validacion.idioma-formato")
        String language,

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.formato-fecha-en-blanco")
        @Pattern(regexp = Formatos.FORMATO_FECHA, message = "error.validacion.formato-fecha")
        String dateFormat,

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.formato-numero-en-blanco")
        @Pattern(regexp = Formatos.FORMATO_NUMERO, message = "error.validacion.formato-numero")
        String numberFormat,

        /** Que exista y este activa lo decide el caso de uso, que normaliza (FIN-29). */
        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.moneda-en-blanco")
        @Pattern(regexp = Formatos.CODIGO_MONEDA, message = "error.validacion.moneda-formato")
        String baseCurrencyCode) {

    public boolean sinCambios() {
        return Stream.of(language, dateFormat, numberFormat, baseCurrencyCode)
                .allMatch(campo -> campo == null);
    }

    public UpdatePreferencesCommand toCommand() {
        return new UpdatePreferencesCommand(language, dateFormat, numberFormat, baseCurrencyCode);
    }
}
