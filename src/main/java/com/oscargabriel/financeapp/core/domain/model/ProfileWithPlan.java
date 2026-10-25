package com.oscargabriel.financeapp.core.domain.model;

/** El perfil de un usuario junto con su plan efectivo (FIN-31), tal como lo presentan las respuestas de /users/me. */
public record ProfileWithPlan(UserProfile profile, Plan plan) {
}
