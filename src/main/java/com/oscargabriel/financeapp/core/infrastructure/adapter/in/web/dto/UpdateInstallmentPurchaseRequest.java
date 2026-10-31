package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.GroupScope;
import com.oscargabriel.financeapp.core.domain.model.UpdateInstallmentPurchaseCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ValorDeEnum;

/** El parche de PATCH /installment-purchases/{id}: scope siempre, y null como "no cambia" en lo demas. */
public record UpdateInstallmentPurchaseRequest(

        @NotBlank(message = "error.validacion.alcance-obligatorio")
        @ValorDeEnum(value = GroupScope.class, message = "error.validacion.alcance-valores")
        String scope,

        @Pattern(regexp = Formatos.NO_EN_BLANCO,
                message = "error.validacion.descripcion-en-blanco")
        @Size(max = 255, message = "error.validacion.descripcion-max-255")
        String description,

        String categoryId) {

    /** Un parche que solo trae el alcance se rechaza en el controlador. */
    public boolean sinCambios() {
        return description == null && categoryId == null;
    }

    /** Solo se llama con el cuerpo ya validado. */
    public UpdateInstallmentPurchaseCommand toCommand() {
        return new UpdateInstallmentPurchaseCommand(GroupScope.valueOf(CreateRecurrenceRequest.normalizado(scope)),
                description, categoryId);
    }
}