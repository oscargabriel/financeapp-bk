package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.web.server.ServerWebExchange;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.dto.ErrorDetail;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.dto.ErrorResponse;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

/**
 * El 401 de la cadena de seguridad no pasa por WebExceptionHandler: se resuelve dentro del filtro,
 * antes de que exista una excepcion que el handler global pueda ver. Esta clase existe para que el
 * cuerpo sea el mismo {"errors":[...]} que el resto del API.

 * El motivo real —token ausente, expirado, mal firmado, de otro emisor, credencial equivocada—
 * solo va al log. El de Spring lo publicaria en la cabecera WWW-Authenticate como
 * error_description, con el detalle tecnico incluido; aqui esa cabecera se emite sin descripcion a
 * proposito (OWASP A05).

 * Desde FA-43 no es un @Component: hay dos cadenas y cada una reta con su propio esquema, asi que
 * SecurityConfig construye una instancia por cadena en vez de compartir un unico bean.
 */
@Slf4j
public class UnauthenticatedEntryPoint implements ServerAuthenticationEntryPoint {

    private static final String CLAVE = "error.autenticacion.requerida";

    private static final byte[] CUERPO_RESPALDO = ("{\"errors\":[{\"code\":\""
            + ErrorCodes.UNAUTHENTICATED.getCode()
            + "\",\"description\":\"Authentication required\",\"field\":\"authorization\"}]}")
            .getBytes(StandardCharsets.UTF_8);

    private final ObjectMapper objectMapper;

    private final TextoTraducidoPort textos;

    /**
     * El esquema que se anuncia, "Basic" o "Bearer", pelado: sin realm, porque el nombre de la
     * aplicacion no tiene por que viajar en la cabecera de un rechazo, y sin error_description.
     */
    private final String reto;

    public UnauthenticatedEntryPoint(ObjectMapper objectMapper, TextoTraducidoPort textos, String reto) {
        this.objectMapper = objectMapper;
        this.textos = textos;
        this.reto = reto;
    }

    @Override
    @NullMarked
    public Mono<Void> commence(ServerWebExchange exchange, AuthenticationException denegada) {
        return Mono.defer(() -> {
            log.warn("Peticion sin autenticacion valida a {}: {}",
                    exchange.getRequest().getPath().value(), denegada.getMessage());

            ServerHttpResponse respuesta = exchange.getResponse();
            respuesta.setStatusCode(HttpStatus.UNAUTHORIZED);
            respuesta.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            respuesta.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, reto);

            byte[] cuerpo = objectMapper.writeValueAsString(new ErrorResponse(List.of(
                    ErrorDetail.of(ErrorCodes.UNAUTHENTICATED.getCode(),
                            textos.texto(CLAVE, List.of(), exchange.getLocaleContext().getLocale()), "authorization")))
            ).getBytes(StandardCharsets.UTF_8);

            return escribirCuerpo(respuesta, cuerpo);
        }).onErrorResume(e -> {
            log.error("Error serializando la respuesta 401", e);
            return escribirCuerpo(exchange.getResponse(), CUERPO_RESPALDO);
        });
    }

    private static Mono<Void> escribirCuerpo(ServerHttpResponse respuesta, byte[] cuerpo) {
        DataBuffer buffer = respuesta.bufferFactory().wrap(cuerpo);
        return respuesta.writeWith(Mono.just(buffer));
    }
}
