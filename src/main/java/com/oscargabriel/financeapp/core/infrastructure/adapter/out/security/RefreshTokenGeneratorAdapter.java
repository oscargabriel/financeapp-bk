package com.oscargabriel.financeapp.core.infrastructure.adapter.out.security;

import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.compartido.domain.model.Sha256;
import com.oscargabriel.financeapp.core.domain.port.out.RefreshTokenGeneratorPort;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * SHA-256 sin sal y no BCrypt: con 256 bits aleatorios no hay diccionario que probar, y el refresh
 * se busca por su hash, cosa que una sal impediria.
 */
@Component
public class RefreshTokenGeneratorAdapter implements RefreshTokenGeneratorPort {

    private static final int BYTES = 32;

    private final SecureRandom aleatorio = new SecureRandom();

    @Override
    public Mono<String> generar() {
        return Mono.fromCallable(() -> {
            byte[] valor = new byte[BYTES];
            aleatorio.nextBytes(valor);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(valor);
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public String hash(String refreshToken) {
        return Sha256.hex(refreshToken);
    }
}
