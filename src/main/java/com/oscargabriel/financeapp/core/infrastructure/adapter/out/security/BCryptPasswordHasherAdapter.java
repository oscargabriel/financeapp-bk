package com.oscargabriel.financeapp.core.infrastructure.adapter.out.security;

import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.domain.port.out.PasswordHasherPort;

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

    @Override
    public String hash(String plainPassword) {
        return passwordEncoder.encode(plainPassword);
    }

    @Override
    public boolean matches(String plainPassword, String passwordHash) {
        return passwordEncoder.matches(plainPassword, passwordHash);
    }

    @Override
    public String decoyHash() {
        return decoyHash;
    }
}
