package com.oscargabriel.financeapp.compartido.infrastructure.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import reactor.core.publisher.Mono;

/**
 * La autenticacion de la cadena Basic (FA-43): una sola credencial compartida, la de
 * spring.security.basic. Se compara el usuario y la clave en tiempo constante, sin usuario en
 * memoria y sin BCrypt: no hay hash que calcular por peticion. El autenticador no se publica como
 * bean, porque un ReactiveAuthenticationManager en el contexto es el que ServerHttpSecurity toma
 * por defecto en cualquier cadena que no declare el suyo.
 */
final class AutenticacionBasic {

    private static final String ROL = "ROLE_SERVICE";
    private static final int BYTES_MINIMOS_CLAVE = 32;

    private AutenticacionBasic() {
    }

    /** El mensaje de error nombra la propiedad y no lleva ningun valor: se loguea al arrancar. */
    static ReactiveAuthenticationManager autenticador(String usuario, String clave, boolean exigirClaveLarga) {
        if (usuario == null || usuario.isBlank()) {
            throw new IllegalStateException("spring.security.basic.username no puede estar vacio");
        }
        if (clave == null || clave.isBlank()) {
            throw new IllegalStateException("spring.security.basic.password no puede estar vacio");
        }
        byte[] usuarioEsperado = usuario.getBytes(StandardCharsets.UTF_8);
        byte[] claveEsperada = clave.getBytes(StandardCharsets.UTF_8);
        if (exigirClaveLarga && claveEsperada.length < BYTES_MINIMOS_CLAVE) {
            throw new IllegalStateException(
                    "spring.security.basic.password debe tener al menos " + BYTES_MINIMOS_CLAVE + " bytes en prod");
        }

        return autenticacion -> {
            Object principal = autenticacion.getPrincipal();
            Object credenciales = autenticacion.getCredentials();
            if (principal == null || credenciales == null) {
                return Mono.error(new BadCredentialsException("Credencial Basic invalida"));
            }
            byte[] usuarioRecibido = principal.toString().getBytes(StandardCharsets.UTF_8);
            byte[] claveRecibida = credenciales.toString().getBytes(StandardCharsets.UTF_8);
            // & y no &&: las dos comparaciones corren siempre, para que el tiempo no delate cual fallo.
            boolean coincide = MessageDigest.isEqual(usuarioEsperado, usuarioRecibido)
                    & MessageDigest.isEqual(claveEsperada, claveRecibida);
            return coincide
                    ? Mono.just(UsernamePasswordAuthenticationToken.authenticated(usuario, null,
                            List.of(new SimpleGrantedAuthority(ROL))))
                    : Mono.error(new BadCredentialsException("Credencial Basic invalida"));
        };
    }
}
