package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.CreateTransactionCommand;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.FechaConOffset;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.MontoNumeric;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ReglasDePartes;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ReglasDeTransferencia;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ValorDeEnum;

/**
 * Un elemento del lote. Los ids y occurredAt llegan como texto para que un valor mal formado salga
 * como error de su indice y no como un cuerpo ilegible.
 *
 * Aqui van las reglas que se deciden mirando solo el elemento. Que las cuentas y la categoria existan
 * y sean del usuario lo decide el caso de uso: por eso un id mal formado se reporta alli como "no existe". Tambien
 * que currencyCode sea una moneda activa y que destinationAmount una cuentas de monedas distintas (FA-51).
 */
@ReglasDeTransferencia
@ReglasDePartes
public record CreateTransactionRequest(

        @NotBlank(message = "error.validacion.tipo-obligatorio")
        @ValorDeEnum(value = TransactionType.class, message = "error.validacion.tipo-movimiento-valores")
        String type,

        @NotBlank(message = "error.validacion.cuenta-obligatoria")
        String accountId,

        String destinationAccountId,

        String categoryId,

        @NotNull(message = "error.validacion.monto-obligatorio")
        @Positive(message = "error.validacion.monto-positivo-signo-por-tipo")
        @MontoNumeric(message = "error.validacion.monto-formato")
        BigDecimal amount,

        /** Lo que entra al destino de una transferencia entre monedas distintas, en la moneda del destino (FA-51). */
        @Positive(message = "error.validacion.monto-destino-positivo")
        @MontoNumeric(message = "error.validacion.monto-destino-formato")
        BigDecimal destinationAmount,

        /** Opcional: sin el, el monto esta en la moneda de la cuenta; con otra, se convierte y queda pendiente (FA-51). */
        @Pattern(regexp = "^\\s*[A-Za-z]{3}\\s*$", message = "error.validacion.moneda-iso")
        String currencyCode,

        @NotBlank(message = "error.validacion.descripcion-obligatoria")
        @Size(max = 255, message = "error.validacion.descripcion-max-255")
        String description,

        /** notes es TEXT; el tope lo fija FA-27 para que un lote de 500 no pase del MB del codec por las notas. */
        @Size(max = 1000, message = "error.validacion.notas-max-1000")
        String notes,

        /** Opcional: sin fecha, el caso de uso pone el instante de la peticion (FA-60). */
        @FechaConOffset
        String occurredAt,

        /** Opcional: las personas con quienes se comparte un gasto o una transferencia (FIN-66). */
        @Size(max = 50, message = "error.validacion.partes-max-50")
        List<@NotNull(message = "error.validacion.parte-nula") @Valid ShareRequest> shares) {

    public CreateTransactionCommand toCommand() {
        return new CreateTransactionCommand(type, accountId, destinationAccountId, categoryId, amount,
                destinationAmount, currencyCode, description, notes, occurredAt,
                shares == null ? null : shares.stream().map(ShareRequest::toCommand).toList(), null);
    }
}
