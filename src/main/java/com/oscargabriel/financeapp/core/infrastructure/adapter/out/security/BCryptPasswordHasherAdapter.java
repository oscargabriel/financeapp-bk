package com.oscargabriel.financeapp.core.infrastructure.adapter.out.security;

import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.domain.port.out.PasswordHasherPort;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Reusa el PasswordEncoder que ya declara SecurityConfig, para que haya un solo algoritmo. */
@Component
public class BCryptPasswordHasherAdapter implements PasswordHasherPort {

    private final PasswordEncoder passwordEncoder;

    private final String decoyHash;

    /**
     * El constructor es explicito porque calcula el senuelo con el encoder recibido: asi su costo
     * es siempre el de un hash real. Se hashea un valor aleatorio que no se conserva.
     */
    public BCryptPasswordHasherAdapter(PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
        this.decoyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * boundedElastic y no parallel: sus hilos admiten bloqueo, y la sal de BCrypt sale de
     * SecureRandom, que en Linux lee /dev/urandom.
     */
    @Override
    public Mono<String> hash(String plainPassword) {
        return Mono.fromCallable(() -> passwordEncoder.encode(plainPassword))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<Boolean> matches(String plainPassword, String passwordHash) {
        return Mono.fromCallable(() -> passwordEncoder.matches(plainPassword, passwordHash))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public String decoyHash() {
        return decoyHash;
    }
}
