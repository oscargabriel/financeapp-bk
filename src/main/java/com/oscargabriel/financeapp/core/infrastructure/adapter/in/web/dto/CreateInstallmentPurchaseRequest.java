package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.CreateInstallmentPurchaseCommand;
import com.oscargabriel.financeapp.core.domain.model.InstallmentPlan;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Fecha;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.MontoNumeric;

/**
 * El alta y la simulacion de una compra en cuotas (FA-108). Que la tarjeta sea del usuario y tenga corte
 * y pago, que la categoria admita gastos, que la fecha no sea futura en su zona y que el monto alcance para la
 * unidad minima de la moneda de la tarjeta en cada cuota (FA-123), lo decide el caso de uso.
 */
public record CreateInstallmentPurchaseRequest(

        @NotBlank(message = "error.validacion.cuenta-obligatoria")
        String accountId,

        @NotBlank(message = "error.validacion.categoria-obligatoria")
        String categoryId,

        @NotNull(message = "error.validacion.monto-obligatorio")
        @Positive(message = "error.validacion.monto-positivo")
        @MontoNumeric(message = "error.validacion.monto-formato")
        BigDecimal amount,

        @NotBlank(message = "error.validacion.descripcion-obligatoria")
        @Size(max = 255, message = "error.validacion.descripcion-max-255")
        String description,

        @NotBlank(message = "error.validacion.fecha-compra-obligatoria")
        @Fecha
        String purchaseDate,

        @NotNull(message = "error.validacion.cuotas-obligatorio")
        @Min(value = 1, message = "error.validacion.cuotas-rango")
        @Max(value = InstallmentPlan.MAXIMO, message = "error.validacion.cuotas-rango")
        Integer installmentCount,

        /** Solo para rechazarlo: compartir junto con una compra en cuotas esta fuera de alcance (FIN-66). Sin el, Jackson lo ignoraria. */
        @Size(max = 0, message = "error.validacion.compra-cuotas-no-se-comparte")
        List<ShareRequest> shares) {

    /** Solo se llama con el cuerpo ya validado. */
    public CreateInstallmentPurchaseCommand toCommand() {
        return new CreateInstallmentPurchaseCommand(accountId, categoryId, amount, description,
                LocalDate.parse(purchaseDate.trim()), installmentCount);
    }
}