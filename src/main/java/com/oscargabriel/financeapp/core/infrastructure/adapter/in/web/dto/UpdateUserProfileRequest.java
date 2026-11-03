package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.util.stream.Stream;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.oscargabriel.financeapp.core.domain.model.UpdateUserProfileCommand;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.ZonaIana;

/** El parche de PATCH /users/me: todo opcional, y null es "no cambia". */
public record UpdateUserProfileRequest(

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.nombre-en-blanco")
        @Size(max = 100, message = "error.validacion.nombre-max-100")
        String firstName,

        /** En blanco borra el apellido: es opcional en la tabla. */
        @Size(max = 100, message = "error.validacion.apellido-max-100")
        String lastName,

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.correo-en-blanco")
        @Size(max = 255, message = "error.validacion.correo-formato")
        @Pattern(regexp = Formatos.EMAIL, message = "error.validacion.correo-formato")
        String email,

        /** En blanco borra el celular, como el apellido. */
        @Pattern(regexp = Formatos.CELULAR, message = Formatos.MENSAJE_CELULAR)
        String phone,

        @Pattern(regexp = Formatos.NO_EN_BLANCO, message = "error.validacion.zona-horaria-en-blanco")
        @ZonaIana
        String timezone,

        /** Sin reglas de formato: solo se compara contra el hash, y solo si el correo cambia. */
        String currentPassword) {

    /** currentPassword no cuenta: sin un campo que cambiar, no hay nada que autorizar. */
    public boolean sinCambios() {
        return Stream.of(firstName, lastName, email, phone, timezone)
                .allMatch(campo -> campo == null);
    }

    public UpdateUserProfileCommand toCommand() {
        return new UpdateUserProfileCommand(firstName, lastName, email, phone, timezone, currentPassword);
    }
}
