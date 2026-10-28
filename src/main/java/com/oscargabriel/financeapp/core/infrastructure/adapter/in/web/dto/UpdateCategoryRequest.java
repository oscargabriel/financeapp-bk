package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.util.stream.Stream;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.CategoryScope;
import com.oscargabriel.financeapp.core.domain.model.UpdateCategoryCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ValorDeEnum;

/**
 * El parche de PATCH /categories/{id}: todo opcional, y null es "no cambia". Cada campo que viene
 * cumple el formato del alta y no puede ir en blanco: a diferencia del alta, un icono o un color
 * vacios no se guardan como null, porque el parche no vacia campos.
 */
public record UpdateCategoryRequest(

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.nombre-en-blanco")
        @Size(max = 60, message = "error.validacion.nombre-max-60")
        String name,

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.alcance-categoria-en-blanco")
        @ValorDeEnum(value = CategoryScope.class, message = "error.validacion.alcance-categoria-valores")
        String appliesTo,

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.icono-en-blanco")
        @Size(max = 40, message = "error.validacion.icono-max-40")
        String icon,

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.color-en-blanco")
        @Pattern(regexp = Formatos.COLOR_HEX, message = "error.validacion.color-formato")
        String color) {

    /** Un parche que no cambia nada se rechaza en el controlador, antes de leer la categoria. */
    public boolean sinCambios() {
        return Stream.of(name, appliesTo, icon, color).allMatch(campo -> campo == null);
    }

    public UpdateCategoryCommand toCommand() {
        return new UpdateCategoryCommand(name, appliesTo, icon, color);
    }
}
