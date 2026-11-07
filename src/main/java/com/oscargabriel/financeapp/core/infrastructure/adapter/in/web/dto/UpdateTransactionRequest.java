package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.util.stream.Stream;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.InstallmentPlan;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UpdateTransactionCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.FechaConOffset;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.MontoNumeric;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ValorDeEnum;

/**
 * El parche de PATCH /transactions/{id}: todo opcional, y null es "no cambia". Cada campo que viene
 * cumple el formato del alta. Las reglas de la transferencia no van aqui, a diferencia de
 * CreateTransactionRequest: sin el movimiento guardado no se sabe el tipo resultante.
 *
 * notes y currencyCode no son modificables: si llegan, el codec los ignora. Si destinationAmount aplica lo decide
 * el caso de uso, con las monedas de las cuentas resultantes.
 */
public record UpdateTransactionRequest(

        @ValorDeEnum(value = TransactionType.class, message = "error.validacion.tipo-movimiento-valores")
        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.tipo-en-blanco")
        String type,

        String accountId,

        String destinationAccountId,

        String categoryId,

        @Positive(message = "error.validacion.monto-positivo-signo-por-tipo")
        @MontoNumeric(message = "error.validacion.monto-formato")
        BigDecimal amount,

        @Pattern(regexp = Formatos.NO_EN_BLANCO,
                message = "error.validacion.descripcion-en-blanco")
        @Size(max = 255, message = "error.validacion.descripcion-max-255")
        String description,

        /** En blanco no es "ahora", como en el alta: en un parche no hay instante que poner por defecto. */
        @FechaConOffset
        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.fecha-en-blanco")
        String occurredAt,

        /** Solo en una transferencia entre monedas distintas: el ajuste del destino convertido (FA-51). */
        @Positive(message = "error.validacion.monto-destino-positivo")
        @MontoNumeric(message = "error.validacion.monto-destino-formato")
        BigDecimal destinationAmount,

        /** Las cuotas de un gasto pendiente: 1 lo deja en una sola, y las reglas de 2 o mas las mira el caso de uso (FIN-266). */
        @Min(value = 1, message = "error.validacion.cuotas-rango")
        @Max(value = InstallmentPlan.MAXIMO, message = "error.validacion.cuotas-rango")
        Integer plannedInstallmentCount) {

    /** Un parche que no cambia nada se rechaza en el controlador, antes de leer el movimiento. */
    public boolean sinCambios() {
        return Stream.of(type, accountId, destinationAccountId, categoryId, amount, description, occurredAt,
                        destinationAmount, plannedInstallmentCount)
                .allMatch(campo -> campo == null);
    }

    public UpdateTransactionCommand toCommand() {
        return new UpdateTransactionCommand(type, accountId, destinationAccountId, categoryId, amount, description,
                occurredAt, destinationAmount, plannedInstallmentCount);
    }
}
