package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.stream.Stream;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.Frequency;
import com.oscargabriel.financeapp.core.domain.model.GroupScope;
import com.oscargabriel.financeapp.core.domain.model.UpdateRecurrenceCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.MontoNumeric;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ValorDeEnum;

/**
 * El parche de PATCH /recurrences/{id}: scope siempre, y lo demas opcional, con null como "no cambia".
 * La forma de la regla resultante no va aqui: sin la serie guardada no se sabe la frecuencia final.
 */
public record UpdateRecurrenceRequest(

        @NotBlank(message = "error.validacion.alcance-obligatorio")
        @ValorDeEnum(value = GroupScope.class, message = "error.validacion.alcance-valores")
        String scope,

        String accountId,

        String categoryId,

        @Positive(message = "error.validacion.monto-positivo-signo-por-tipo")
        @MontoNumeric(message = "error.validacion.monto-formato")
        BigDecimal amount,

        @Pattern(regexp = Formatos.NO_EN_BLANCO,
                message = "error.validacion.descripcion-en-blanco")
        @Size(max = 255, message = "error.validacion.descripcion-max-255")
        String description,

        @ValorDeEnum(value = Frequency.class, message = "error.validacion.frecuencia-valores")
        String frequency,

        @Min(value = 1, message = "error.serie.intervalo-minimo")
        Integer interval,

        @ValorDeEnum(value = DayOfWeek.class, message = "error.validacion.dia-semana-valores")
        String dayOfWeek,

        @Min(value = 1, message = "error.serie.dia-mes-rango")
        @Max(value = 31, message = "error.serie.dia-mes-rango")
        Integer dayOfMonth) {

    /** Un parche que solo trae el alcance se rechaza en el controlador, antes de leer la serie. */
    public boolean sinCambios() {
        return Stream.of(accountId, categoryId, amount, description, frequency, interval, dayOfWeek, dayOfMonth)
                .allMatch(campo -> campo == null);
    }

    /** Solo se llama con el cuerpo ya validado. Un texto en blanco de un enum es "no cambia". */
    public UpdateRecurrenceCommand toCommand() {
        return new UpdateRecurrenceCommand(
                GroupScope.valueOf(CreateRecurrenceRequest.normalizado(scope)),
                accountId,
                categoryId,
                amount,
                description,
                vacio(frequency) ? null : Frequency.valueOf(CreateRecurrenceRequest.normalizado(frequency)),
                interval,
                vacio(dayOfWeek) ? null : DayOfWeek.valueOf(CreateRecurrenceRequest.normalizado(dayOfWeek)),
                dayOfMonth);
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
