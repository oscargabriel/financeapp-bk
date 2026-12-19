package com.oscargabriel.financeapp.core.application.usecase;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.application.config.IntentosDeLoginProperties;

/**
 * Cuenta los intentos de login por par correo e IP y por IP global, en la memoria de la instancia
 * (design.md de FIN-291 y FIN-306). El intento se reserva antes de verificar la contrasena para
 * frenar rafagas concurrentes antes de ejecutar BCrypt. El correo llega ya normalizado.
 */
@Component
public class IntentosDeLogin {

    private static final byte[] SEPARADOR = {0};

    private final Clock clock;
    private final ConteoAcotado pares;
    private final ConteoAcotado ips;

    public IntentosDeLogin(Clock clock, IntentosDeLoginProperties propiedades) {
        this.clock = clock;
        this.pares = new ConteoAcotado(propiedades.maxFallos(), propiedades.ventana(), propiedades.maxEntradas());
        this.ips = new ConteoAcotado(propiedades.maxFallosIp(), propiedades.ventanaIp(), propiedades.maxEntradas());
    }

    /**
     * Comprueba el limite por IP y por par, reserva un intento si ninguno esta bloqueado y devuelve
     * cuanto falta para reintentar (cero si puede seguir). Si alguno ya estaba bloqueado, no reserva
     * ni alarga la espera; una IP bloqueada tampoco inserta correos nuevos en {@code pares}.
     */
    public Reserva reservar(String correo, String ip) {
        Instant ahora = clock.instant();
        String claveIp = clave(ip);
        String clavePar = clave(correo, ip);
        Duration esperaIp = ips.esperaActual(claveIp, ahora);
        if (!esperaIp.isZero()) {
            Duration esperaPar = pares.esperaActual(clavePar, ahora);
            return new Reserva(maxima(esperaIp, esperaPar), null);
        }
        Duration esperaPar = pares.reservar(clavePar, ahora);
        if (!esperaPar.isZero()) {
            return new Reserva(esperaPar, null);
        }
        Duration esperaIpTrasReservar = ips.reservar(claveIp, ahora);
        if (!esperaIpTrasReservar.isZero()) {
            pares.devolver(clavePar, ahora);
            return new Reserva(esperaIpTrasReservar, null);
        }
        return new Reserva(Duration.ZERO, ahora);
    }

    /** La sesion se abrio: el par empieza de cero y la IP recupera solo el intento reservado. */
    public void acierto(String correo, String ip, Instant intento) {
        pares.borrar(clave(correo, ip));
        ips.devolver(clave(ip), intento);
    }

    /**
     * El login no llego a decidir si la contrasena era buena: se quita el intento reservado de ambos
     * conteos, una sola ocurrencia de ese instante.
     */
    public void devolver(String correo, String ip, Instant intento) {
        pares.devolver(clave(correo, ip), intento);
        ips.devolver(clave(ip), intento);
    }

    /** Los pares que se recuerdan ahora. */
    int tamano() {
        return pares.tamano();
    }

    /** Las IPs que se recuerdan ahora. */
    int tamanoIps() {
        return ips.tamano();
    }

    private static Duration maxima(Duration a, Duration b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    /** El SHA-256 del par: tamaño fijo y sin retener correos en memoria. */
    private static String clave(String correo, String ip) {
        return sha256(correo.getBytes(StandardCharsets.UTF_8), SEPARADOR, ip.getBytes(StandardCharsets.UTF_8));
    }

    /** El SHA-256 de la IP: tamaño fijo aunque X-Forwarded-For traiga una cadena larga. */
    private static String clave(String ip) {
        return sha256(ip.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256(byte[]... partes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (byte[] parte : partes) {
                digest.update(parte);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("El JDK no trae SHA-256", e);
        }
    }

    /**
     * Conteo de intentos en ventana deslizante acotado en memoria: descarta primero entradas
     * vencidas y, si no alcanza, la del fallo mas antiguo.
     */
    private static final class ConteoAcotado {

        private final int maxFallos;
        private final Duration ventana;
        private final int maxEntradas;
        private final Map<String, Entrada> entradas = new ConcurrentHashMap<>();
        /** Solo se insertan claves nuevas con este candado: asi el tope se mide y se respeta sin carreras. */
        private final Object altas = new Object();

        ConteoAcotado(int maxFallos, Duration ventana, int maxEntradas) {
            this.maxFallos = maxFallos;
            this.ventana = ventana;
            this.maxEntradas = maxEntradas;
        }

        Duration esperaActual(String clave, Instant ahora) {
            Entrada actual = entradas.get(clave);
            if (actual != null && actual.intentos().size() >= maxFallos) {
                Instant libre = actual.ultimo().plus(ventana);
                if (ahora.isBefore(libre)) {
                    return Duration.between(ahora, libre);
                }
            }
            return Duration.ZERO;
        }

        Duration reservar(String clave, Instant ahora) {
            Duration[] espera = {Duration.ZERO};
            if (entradas.computeIfPresent(clave, (k, actual) -> reservarEn(actual, ahora, espera)) == null) {
                synchronized (altas) {
                    if (!entradas.containsKey(clave) && entradas.size() >= maxEntradas) {
                        liberarLugar(ahora);
                    }
                    entradas.compute(clave, (k, actual) -> reservarEn(actual, ahora, espera));
                }
            }
            return espera[0];
        }

        void borrar(String clave) {
            entradas.remove(clave);
        }

        void devolver(String clave, Instant intento) {
            entradas.computeIfPresent(clave, (k, actual) -> {
                List<Instant> restantes = new ArrayList<>(actual.intentos());
                if (!restantes.remove(intento)) {
                    return actual;
                }
                return restantes.isEmpty() ? null : new Entrada(List.copyOf(restantes));
            });
        }

        int tamano() {
            return entradas.size();
        }

        private Entrada reservarEn(Entrada actual, Instant ahora, Duration[] espera) {
            List<Instant> vigentes = actual == null ? List.of() : actual.intentos();
            if (vigentes.size() >= maxFallos) {
                Instant libre = actual.ultimo().plus(ventana);
                if (ahora.isBefore(libre)) {
                    espera[0] = Duration.between(ahora, libre);
                    return actual;
                }
                vigentes = List.of();
            } else {
                vigentes = vigentes.stream().filter(intento -> !vencido(intento, ahora)).toList();
            }
            List<Instant> intentos = new ArrayList<>(vigentes);
            intentos.add(ahora);
            return new Entrada(List.copyOf(intentos));
        }

        private void liberarLugar(Instant ahora) {
            for (Map.Entry<String, Entrada> entrada : entradas.entrySet()) {
                if (vencido(entrada.getValue().ultimo(), ahora)) {
                    entradas.remove(entrada.getKey(), entrada.getValue());
                }
            }
            while (entradas.size() >= maxEntradas) {
                Optional<Map.Entry<String, Entrada>> candidata = entradas.entrySet().stream()
                        .min(Comparator.comparing(entrada -> entrada.getValue().ultimo()));
                if (candidata.isEmpty()) {
                    break;
                }
                Map.Entry<String, Entrada> entrada = candidata.get();
                entradas.remove(entrada.getKey(), entrada.getValue());
            }
        }

        private boolean vencido(Instant intento, Instant ahora) {
            return !intento.plus(ventana).isAfter(ahora);
        }
    }

    /**
     * Lo que contesta {@link #reservar}: lo que falta para reintentar (cero si puede seguir) y el
     * instante del intento reservado, o {@code null} si estaba bloqueado y no se reservo nada.
     */
    public record Reserva(Duration espera, Instant intento) {
    }

    /** Los instantes de los intentos reservados, del mas antiguo al mas reciente. */
    private record Entrada(List<Instant> intentos) {

        Instant ultimo() {
            return intentos.get(intentos.size() - 1);
        }
    }
}
