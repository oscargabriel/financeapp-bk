package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.CreateRecurrenceCommand;
import com.oscargabriel.financeapp.core.domain.model.Frequency;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Fecha;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.MontoNumeric;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ReglasDeSerie;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ValorDeEnum;

/**
 * El alta de una serie (FA-107). Las reglas que cruzan campos —el tipo, el dia segun la frecuencia,
 * el fin— las aplica @ReglasDeSerie, cada error sobre su campo. Que la cuenta y la categoria sean del
 * usuario, y el tope de ocurrencias, los decide el caso de uso.
 */
@ReglasDeSerie
public record CreateRecurrenceRequest(

        @NotBlank(message = "error.validacion.tipo-obligatorio")
        @ValorDeEnum(value = TransactionType.class, message = "error.validacion.tipo-serie-valores")
        String type,

        @NotBlank(message = "error.validacion.cuenta-obligatoria")
        String accountId,

        @NotBlank(message = "error.validacion.categoria-obligatoria")
        String categoryId,

        @NotNull(message = "error.validacion.monto-obligatorio")
        @Positive(message = "error.validacion.monto-positivo-signo-por-tipo")
        @MontoNumeric(message = "error.validacion.monto-formato")
        BigDecimal amount,

        @NotBlank(message = "error.validacion.descripcion-obligatoria")
        @Size(max = 255, message = "error.validacion.descripcion-max-255")
        String description,

        @NotBlank(message = "error.validacion.frecuencia-obligatoria")
        @ValorDeEnum(value = Frequency.class, message = "error.validacion.frecuencia-valores")
        String frequency,

        /** Opcional: sin el, cada semana o cada mes. */
        Integer interval,

        @ValorDeEnum(value = DayOfWeek.class, message = "error.validacion.dia-semana-valores")
        String dayOfWeek,

        Integer dayOfMonth,

        @NotBlank(message = "error.validacion.fecha-inicio-obligatoria")
        @Fecha
        String startDate,

        @Fecha
        String endDate,

        @Min(value = 1, message = "error.validacion.repeticiones-rango")
        @Max(value = 500, message = "error.validacion.repeticiones-rango")
        Integer occurrences,

        /** Solo para rechazarlo: compartir junto con Repetir esta fuera de alcance (FIN-66). Sin el, Jackson lo ignoraria. */
        @Size(max = 0, message = "error.validacion.serie-no-se-comparte")
        List<ShareRequest> shares) {

    /** Sin interval, cada semana o cada mes. */
    public int intervalOrDefault() {
        return interval == null ? 1 : interval;
    }

    /** Solo se llama con el cuerpo ya validado: cada texto se puede convertir. */
    public CreateRecurrenceCommand toCommand() {
        return new CreateRecurrenceCommand(
                TransactionType.valueOf(normalizado(type)),
                accountId,
                categoryId,
                amount,
                description,
                Frequency.valueOf(normalizado(frequency)),
                intervalOrDefault(),
                dayOfWeek == null ? null : DayOfWeek.valueOf(normalizado(dayOfWeek)),
                dayOfMonth,
                LocalDate.parse(startDate.trim()),
                endDate == null || endDate.isBlank() ? null : LocalDate.parse(endDate.trim()),
                occurrences);
    }

    static String normalizado(String valor) {
        return valor.trim().toUpperCase(Locale.ROOT);
    }
}
