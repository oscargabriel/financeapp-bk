package com.oscargabriel.financeapp.compartido.infrastructure.config;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import com.oscargabriel.financeapp.compartido.domain.model.PreferenciasDeLaPeticion;

import reactor.core.publisher.Mono;

/**
 * Va justo despues de la autenticacion de la cadena JWT, junto a {@link IdiomaDelToken}: lleva la zona
 * y la moneda base que el decoder puso en el Jwt al contexto de Reactor del resto de la cadena, para
 * que los casos de uso no vuelvan a leerlas de la base. Sin autenticacion JWT, con un token que no
 * trae las dos o con una zona que el JDK no reconoce, la cadena sigue sin tocar el contexto: el caso
 * de uso que la pida lee la base y falla solo donde fallaba antes.
 *
 * <p>{@code chain.filter} se llama una sola vez: devuelve {@code Mono<Void>}, asi que un
 * {@code switchIfEmpty(chain.filter(...))} detras de un {@code flatMap} que ya lo llamo correria la
 * cadena dos veces.
 */
public class PreferenciasDelToken implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        return ReactiveSecurityContextHolder.getContext()
                .map(contexto -> preferencias(contexto.getAuthentication()))
                .defaultIfEmpty(Optional.empty())
                .flatMap(preferencias -> preferencias
                        .map(p -> chain.filter(exchange).contextWrite(p::enContexto))
                        .orElseGet(() -> chain.filter(exchange)));
    }

    private static Optional<PreferenciasDeLaPeticion> preferencias(Authentication autenticacion) {
        if (!(autenticacion instanceof JwtAuthenticationToken token)) {
            return Optional.empty();
        }
        Jwt jwt = token.getToken();
        String zona = jwt.getClaimAsString(JwtConfig.CLAIM_ZONA);
        String moneda = jwt.getClaimAsString(JwtConfig.CLAIM_MONEDA_BASE);
        if (zona == null || moneda == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new PreferenciasDeLaPeticion(
                    UUID.fromString(jwt.getSubject()), ZoneId.of(zona), moneda));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }
}
