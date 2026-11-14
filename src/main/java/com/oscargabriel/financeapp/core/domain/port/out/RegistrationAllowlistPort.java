package com.oscargabriel.financeapp.core.domain.port.out;

import reactor.core.publisher.Mono;

public interface RegistrationAllowlistPort {

    /**
     * TRUE si la lista de admitidos tiene el correo exacto o su dominio completo. Recibe el correo ya
     * normalizado (recortado y en minusculas), que es como se guarda la lista.
     */
    Mono<Boolean> isAllowed(String email);

    /**
     * TRUE si el celular, en E.164 y tal como lo guarda el perfil, esta en la lista de admitidos. Compara
     * exacto: no aplica la regla del dominio del correo (FIN-206, decision 3).
     */
    Mono<Boolean> isPhoneAllowed(String phone);
}
