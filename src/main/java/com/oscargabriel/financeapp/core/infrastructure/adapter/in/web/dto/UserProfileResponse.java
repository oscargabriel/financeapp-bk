package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import com.oscargabriel.financeapp.core.domain.model.ProfileWithPlan;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;

/**
 * El perfil en las respuestas de GET y PATCH /users/me. Se construye campo por campo, como
 * RegisterUserResponse, para que una columna nueva del usuario no salga sin que nadie lo decida.
 * hasPassword y googleLinked dicen con que metodos entra el usuario (FIN-53), y telegramLinked si tiene un
 * chat del bot vinculado con el celular admitido (FIN-60). plan es FREE, COURTESY o PAID (FIN-31, FIN-176):
 * el efectivo de este momento, no un dato del token.
 */
public record UserProfileResponse(
        String id,
        String email,
        String firstName,
        String lastName,
        String phone,
        String baseCurrencyCode,
        String timezone,
        boolean hasPassword,
        boolean googleLinked,
        boolean telegramLinked,
        String plan) {

    public static UserProfileResponse from(ProfileWithPlan conPlan) {
        UserProfile perfil = conPlan.profile();
        return new UserProfileResponse(
                perfil.id().toString(),
                perfil.email(),
                perfil.firstName(),
                perfil.lastName(),
                perfil.phone(),
                perfil.baseCurrencyCode(),
                perfil.timezone(),
                perfil.hasPassword(),
                perfil.googleLinked(),
                perfil.telegramLinked(),
                conPlan.plan().name());
    }
}
