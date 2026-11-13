package com.oscargabriel.financeapp.compartido.infrastructure.config;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

import com.oscargabriel.financeapp.compartido.domain.model.SesionAbierta;
import com.oscargabriel.financeapp.compartido.domain.port.out.SesionDelTokenPort;

import reactor.core.publisher.Mono;

/**
 * La clave de firma vive aqui y en ningun otro sitio: el que emite los tokens y el que los valida
 * tienen que compartirla, y leerla dos veces por separado abriria la puerta a que una de las dos
 * lecturas cambie sola y el API deje de aceptar sus propios tokens.
 */
@Configuration
public class JwtConfig {

    /** HS256 exige una clave de al menos 256 bits: con menos, Nimbus rechaza firmar. */
    private static final int BYTES_MINIMOS_SECRETO = 32;

    public static final MacAlgorithm ALGORITMO = MacAlgorithm.HS256;

    /** El claim con la version de sesion del usuario al emitir el access (FIN-47). */
    public static final String CLAIM_VERSION_DE_SESION = "sv";

    /** El claim con la sesion (el {@code family_id} del refresh) a la que pertenece el access (FIN-286). */
    public static final String CLAIM_SESION = "sid";

    /**
     * El idioma guardado del usuario, que el decoder agrega al Jwt que entrega (FIN-189). Nunca
     * viene del token firmado: lo pone el decoder con lo que leyo de la base.
     */
    public static final String CLAIM_IDIOMA = "idioma";

    /** La zona horaria guardada del usuario, que el decoder agrega igual que el idioma (FIN-292). */
    public static final String CLAIM_ZONA = "zona";

    /** El codigo de la moneda base guardada del usuario, que el decoder agrega igual que el idioma (FIN-292). */
    public static final String CLAIM_MONEDA_BASE = "moneda";

    /**
     * Fallar al construir el bean deja el contexto abajo en el arranque. Sin esta comprobacion, un
     * secreto corto pasaria el despliegue y reventaria como 500 en el primer login.
     */
    @Bean
    public SecretKey jwtSigningKey(@Value("${spring.security.jwt.secret}") String secreto) {
        byte[] clave = secreto.getBytes(StandardCharsets.UTF_8);
        if (clave.length < BYTES_MINIMOS_SECRETO) {
            throw new IllegalStateException("spring.security.jwt.secret debe tener al menos "
                    + BYTES_MINIMOS_SECRETO + " bytes para firmar con " + ALGORITMO.getName());
        }
        return new SecretKeySpec(clave, ALGORITMO.getName());
    }

    /**
     * Ademas de la firma valida la expiracion y el emisor. Sin lo segundo, un token firmado con la
     * misma clave por otro servicio del mismo despliegue entraria aqui como propio.
     *
     * Despues consulta la sesion (FIN-47): firma, emisor y vencimiento no bastan para dejar de
     * aceptar un token tras un cambio de contrasena o una desactivacion. Es una consulta por request,
     * a proposito: una cache volveria a dejar pasar el token hasta que expirara la entrada. Desde
     * FIN-286 la misma consulta comprueba que la sesion del token siga abierta: el logout y el reuso
     * de un refresh dejan de servir su access en la peticion siguiente.
     */
    @Bean
    public ReactiveJwtDecoder jwtDecoder(SecretKey clave,
            @Value("${spring.security.jwt.issuer}") String emisor,
            SesionDelTokenPort sesiones) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withSecretKey(clave)
                .macAlgorithm(ALGORITMO)
                .build();

        OAuth2TokenValidator<Jwt> validador = JwtValidators.createDefaultWithValidators(
                new JwtClaimValidator<String>(JwtClaimNames.ISS, emisor::equals));
        decoder.setJwtValidator(validador);
        return token -> decoder.decode(token)
                .flatMap(jwt -> conSesionAbierta(jwt, sesiones));
    }

    /**
     * BadJwtException y no otra: el resource server solo convierte esa en el 401 del entry point, y
     * cualquier otra JwtException en un 500. El motivo va al log, nunca al cliente.
     */
    private static Mono<Jwt> conSesionAbierta(Jwt jwt, SesionDelTokenPort sesiones) {
        UUID usuario;
        try {
            usuario = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            return Mono.error(new BadJwtException("El subject no es un usuario", e));
        }
        if (!(jwt.getClaims().get(CLAIM_VERSION_DE_SESION) instanceof Number version)) {
            return Mono.error(new BadJwtException("El token no trae la version de sesion"));
        }
        UUID sesion;
        try {
            sesion = UUID.fromString(jwt.getClaimAsString(CLAIM_SESION));
        } catch (IllegalArgumentException | NullPointerException e) {
            return Mono.error(new BadJwtException("El token no dice a que sesion pertenece", e));
        }
        return sesiones.sesionAbierta(usuario, version.longValue(), sesion)
                .map(abierta -> conPreferencias(jwt, abierta))
                .switchIfEmpty(Mono.error(() -> new BadJwtException("La sesion del token ya no esta abierta")));
    }

    /**
     * El idioma, la zona y la moneda base salen de la base y pisan los claims homonimos que traiga el
     * token: un cliente no elige sus preferencias metiendolas en un token.
     */
    private static Jwt conPreferencias(Jwt jwt, SesionAbierta abierta) {
        return Jwt.withTokenValue(jwt.getTokenValue())
                .headers(cabeceras -> cabeceras.putAll(jwt.getHeaders()))
                .claims(claims -> {
                    claims.putAll(jwt.getClaims());
                    claims.put(CLAIM_IDIOMA, abierta.idioma());
                    claims.put(CLAIM_ZONA, abierta.zona());
                    claims.put(CLAIM_MONEDA_BASE, abierta.monedaBase());
                })
                .build();
    }
}
