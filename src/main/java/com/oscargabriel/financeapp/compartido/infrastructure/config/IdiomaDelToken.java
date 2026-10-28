package com.oscargabriel.financeapp.compartido.infrastructure.config;

import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.IdiomaDeLaPeticion;

import reactor.core.publisher.Mono;

/**
 * Va justo despues de la autenticacion de la cadena JWT: copia el idioma que el decoder puso en el
 * Jwt al atributo del exchange. WebExceptionHandler no ve el principal pero si los atributos, que
 * comparten mapa con el exchange que Spring Security muta.
 */
public class IdiomaDelToken implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        return ReactiveSecurityContextHolder.getContext()
                .flatMap(contexto -> Mono.justOrEmpty(contexto.getAuthentication()))
                .filter(JwtAuthenticationToken.class::isInstance)
                .flatMap(autenticacion -> Mono.justOrEmpty(((JwtAuthenticationToken) autenticacion).getToken()
                        .getClaimAsString(JwtConfig.CLAIM_IDIOMA)))
                .doOnNext(idioma -> exchange.getAttributes().put(IdiomaDeLaPeticion.ATRIBUTO, idioma))
                .then(Mono.defer(() -> chain.filter(exchange)));
    }
}
