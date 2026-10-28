package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.CategoryScope;
import com.oscargabriel.financeapp.core.domain.model.CreateCategoryCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ValorDeEnum;

/**
 * Cuerpo del alta de una categoria. Aqui va el formato; que el nombre no lo use otra categoria viva
 * del usuario lo decide el indice unico de la base.
 */
public record CreateCategoryRequest(

        @NotBlank(message = "error.validacion.nombre-obligatorio")
        @Size(max = 60, message = "error.validacion.nombre-max-60")
        String name,

        @NotBlank(message = "error.validacion.alcance-categoria-obligatorio")
        @ValorDeEnum(value = CategoryScope.class, message = "error.validacion.alcance-categoria-valores")
        String appliesTo,

        @NotBlank(message = "error.validacion.icono-obligatorio")
        @Size(max = 40, message = "error.validacion.icono-max-40")
        String icon,

        @NotBlank(message = "error.validacion.color-obligatorio")
        @Pattern(regexp = Formatos.COLOR_HEX, message = "error.validacion.color-formato")
        String color) {

    public CreateCategoryCommand toCommand() {
        return new CreateCategoryCommand(name, appliesTo, icon, color);
    }
}
