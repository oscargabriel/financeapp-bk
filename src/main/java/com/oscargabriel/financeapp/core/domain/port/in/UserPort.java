package com.oscargabriel.financeapp.core.domain.port.in;

import java.util.UUID;

import com.oscargabriel.financeapp.core.domain.model.ChangePasswordCommand;
import com.oscargabriel.financeapp.core.domain.model.FirstPasswordCommand;
import com.oscargabriel.financeapp.core.domain.model.ProfileWithPlan;
import com.oscargabriel.financeapp.core.domain.model.TelegramLink;
import com.oscargabriel.financeapp.core.domain.model.UpdateUserProfileCommand;

import reactor.core.publisher.Mono;

public interface UserPort {

    /**
     * El perfil con su plan efectivo (FIN-31). Un usuario desactivado o borrado con el token aun vigente sale
     * como 401, no como vacio, y sin consultar el plan.
     */
    Mono<ProfileWithPlan> get(UUID userId);

    /** Cambiar el correo exige la contrasena actual. Las preferencias se cambian con PreferencePort (FIN-255). */
    Mono<ProfileWithPlan> update(UUID userId, UpdateUserProfileCommand command);

    /**
     * Desvincula el chat de Telegram y, con removePhone, borra el celular. Sin chat vinculado responde el
     * perfil igual, sin aviso (FIN-148).
     */
    Mono<ProfileWithPlan> unlinkTelegram(UUID userId, boolean removePhone);

    /**
     * Abre un pedido de vinculacion y devuelve el enlace del bot que lo lleva. Exige acceso total y un
     * celular admitido; un pedido nuevo invalida el anterior (FIN-206).
     */
    Mono<TelegramLink> requestTelegramLink(UUID userId);

    Mono<Void> changePassword(UUID userId, ChangePasswordCommand command);

    /** Un usuario sin contrasena define la primera, confirmando su identidad con Google (FIN-53). */
    Mono<Void> setFirstPassword(UUID userId, FirstPasswordCommand command);
}
