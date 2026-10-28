package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.SinRepetidos;

/**
 * Los pendientes a rechazar (FIN-68) o a aprobar (FIN-139) en una peticion. Los errores de un id salen sobre su
 * posicion, ids[i]; los del lote entero, sobre ids. Si cada id es un pendiente del usuario lo decide el caso de uso.
 */
public record PendingBatchRequest(

        @NotNull(message = "error.validacion.ids-obligatorios")
        @Size(min = 1, max = 100, message = "error.validacion.lote-ids-tamano")
        @SinRepetidos
        List<@NotBlank(message = "error.validacion.id-obligatorio")
                @Pattern(regexp = Formatos.UUID, message = "error.validacion.id-uuid") String> ids) {

    public List<UUID> toIds() {
        return ids.stream().map(id -> UUID.fromString(id.trim())).toList();
    }
}
