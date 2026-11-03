package com.oscargabriel.financeapp.core.domain.port.in;

import java.util.UUID;

import com.oscargabriel.financeapp.core.domain.model.ProfileWithPlan;
import com.oscargabriel.financeapp.core.domain.model.UpdatePreferencesCommand;

import reactor.core.publisher.Mono;

public interface PreferencePort {

    /**
     * Cambiar la moneda base exige que este activa y que tenga alguna tasa USD→moneda: sin ninguna es 502
     * (FIN-29). Un usuario desactivado o borrado con el token aun vigente sale como 401. Responde el perfil
     * completo con su plan efectivo.
     */
    Mono<ProfileWithPlan> update(UUID userId, UpdatePreferencesCommand command);
}
