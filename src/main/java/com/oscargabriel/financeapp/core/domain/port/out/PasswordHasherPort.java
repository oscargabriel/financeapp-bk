package com.oscargabriel.financeapp.core.domain.port.out;

import reactor.core.publisher.Mono;

/**
 * Aisla al caso de uso del algoritmo de hash y de Spring Security. Cambiar BCrypt por Argon2 no
 * deberia tocar la logica del registro.
 */
public interface PasswordHasherPort {

    /**
     * El calculo no corre en el hilo de quien se suscribe: cuesta CPU y no debe detener el event
     * loop. Nada se calcula hasta la suscripcion.
     */
    Mono<String> hash(String plainPassword);

    /**
     * El hash nunca se compara con equals: lleva la sal dentro, asi que la misma clave produce
     * uno distinto cada vez y solo el algoritmo sabe verificarlo. Igual que {@link #hash}, el
     * calculo corre fuera del hilo de quien se suscribe.
     */
    Mono<Boolean> matches(String plainPassword, String passwordHash);

    /**
     * Un hash del mismo algoritmo y costo que los de {@link #hash}, de una clave que nadie conoce.
     * Existe para que el login verifique contra algo cuando no hay hash guardado y tarde lo mismo
     * que con uno real. Su resultado nunca autentica: quien lo use lo descarta.
     */
    String decoyHash();
}
