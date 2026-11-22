package com.oscargabriel.financeapp.compartido.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * Tokens para los tests de la cadena de seguridad. Firma con el mismo secreto y el mismo emisor
 * que declara src/test/resources/application.yaml, asi que un token de aqui es indistinguible de
 * uno que emita la aplicacion en la suite.
 */
public final class TokenMother {

    public static final String SECRETO = "secreto-de-pruebas-de-32-bytes!!";

    public static final String EMISOR = "financeapp-bk-test";

    public static final UUID USUARIO = UUID.fromString("10000000-0000-7000-8000-000000000001");

    /** La version de sesion con la que se firman los tokens validos (FIN-47). */
    public static final long VERSION_DE_SESION = 0L;

    /** La sesion (el family_id del refresh) con la que se firman los tokens validos (FIN-286). */
    public static final UUID SESION = UUID.fromString("20000000-0000-7000-8000-000000000001");

    private TokenMother() {
    }

    public static String valido() {
        return firmado(SECRETO, EMISOR, Instant.now().plus(1, ChronoUnit.HOURS));
    }

    public static String expirado() {
        return firmado(SECRETO, EMISOR, Instant.now().minus(1, ChronoUnit.MINUTES));
    }

    /** Bien formado y sin expirar, pero firmado por quien no tiene la clave de esta aplicacion. */
    public static String conOtraFirma() {
        return firmado("otro-secreto-igual-de-largo!!!!!", EMISOR,
                Instant.now().plus(1, ChronoUnit.HOURS));
    }

    /** Firma valida y emisor ajeno: el caso de otro servicio que comparte la clave por error. */
    public static String deOtroEmisor() {
        return firmado(SECRETO, "otra-aplicacion", Instant.now().plus(1, ChronoUnit.HOURS));
    }

    /** Firma, emisor y vencimiento validos, sin la version de sesion: un token de antes de FIN-47. */
    public static String sinVersionDeSesion() {
        return firmado(base(EMISOR, USUARIO.toString())
                .expirationTime(Date.from(Instant.now().plus(1, ChronoUnit.HOURS)))
                .claim("sid", SESION.toString())
                .build(), SECRETO);
    }

    /** Con la version de sesion y sin la sesion: el access que se emitio antes de FIN-286. */
    public static String sinSesion() {
        return firmado(base(EMISOR, USUARIO.toString())
                .expirationTime(Date.from(Instant.now().plus(1, ChronoUnit.HOURS)))
                .claim("sv", VERSION_DE_SESION)
                .build(), SECRETO);
    }

    /** Valido en todo menos la sesion, que no tiene forma de UUID. */
    public static String conSesionQueNoEsUuid() {
        return firmado(base(EMISOR, USUARIO.toString())
                .expirationTime(Date.from(Instant.now().plus(1, ChronoUnit.HOURS)))
                .claim("sv", VERSION_DE_SESION)
                .claim("sid", "no-es-un-uuid")
                .build(), SECRETO);
    }

    /** Valido, pero con un claim idioma que un cliente se puso solo: el decoder tiene que pisarlo (FIN-189). */
    public static String conIdiomaPropio(String idioma) {
        return firmado(base(EMISOR, USUARIO.toString())
                .expirationTime(Date.from(Instant.now().plus(1, ChronoUnit.HOURS)))
                .claim("sv", VERSION_DE_SESION)
                .claim("sid", SESION.toString())
                .claim("idioma", idioma)
                .build(), SECRETO);
    }

    /** Valido, pero con claims zona y moneda que un cliente se puso solo: el decoder tiene que pisarlos (FIN-292). */
    public static String conPreferenciasPropias(String zona, String moneda) {
        return firmado(base(EMISOR, USUARIO.toString())
                .expirationTime(Date.from(Instant.now().plus(1, ChronoUnit.HOURS)))
                .claim("sv", VERSION_DE_SESION)
                .claim("sid", SESION.toString())
                .claim("zona", zona)
                .claim("moneda", moneda)
                .build(), SECRETO);
    }

    /** Valido en todo menos el subject, que no es un UUID y no identifica a nadie. */
    public static String conSujetoQueNoEsUuid() {
        return firmado(base(EMISOR, "no-es-un-uuid")
                .expirationTime(Date.from(Instant.now().plus(1, ChronoUnit.HOURS)))
                .claim("sv", VERSION_DE_SESION)
                .claim("sid", SESION.toString())
                .build(), SECRETO);
    }

    private static String firmado(String secreto, String emisor, Instant expiracion) {
        return firmado(base(emisor, USUARIO.toString())
                .expirationTime(Date.from(expiracion))
                .claim("sv", VERSION_DE_SESION)
                .claim("sid", SESION.toString())
                .build(), secreto);
    }

    private static JWTClaimsSet.Builder base(String emisor, String sujeto) {
        return new JWTClaimsSet.Builder()
                .issuer(emisor)
                .subject(sujeto)
                .issueTime(Date.from(Instant.now().minus(1, ChronoUnit.MINUTES)));
    }

    private static String firmado(JWTClaimsSet claims, String secreto) {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try {
            jwt.sign(new MACSigner(new SecretKeySpec(secreto.getBytes(), JWSAlgorithm.HS256.getName())));
        } catch (JOSEException e) {
            throw new IllegalStateException("no se pudo firmar el token de prueba", e);
        }
        return jwt.serialize();
    }
}
