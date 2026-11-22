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
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.application.config.IntentosDeLoginProperties;

import lombok.AllArgsConstructor;

/**
 * Cuenta los intentos de login por par correo e IP, en la memoria de la instancia (design.md de
 * FIN-291). El intento se reserva antes de verificar la contrasena: entre mirar y anotar pasaria un
 * BCrypt, y las peticiones lanzadas a la vez pasarian todas. El correo llega ya normalizado.
 */
@Component
@AllArgsConstructor
public class IntentosDeLogin {

    private static final byte SEPARADOR = 0;

    private final Clock clock;
    private final IntentosDeLoginProperties propiedades;
    private final Map<String, Entrada> entradas = new ConcurrentHashMap<>();
    /** Solo se insertan pares nuevos con este candado: asi el tope se mide y se respeta sin carreras. */
    private final Object altas = new Object();

    /**
     * Cuenta un intento del par y devuelve cuanto falta para poder reintentar: cero si puede seguir.
     * Bloqueado no reserva nada, asi que insistir no alarga la espera.
     */
    public Reserva reservar(String correo, String ip) {
        String clave = clave(correo, ip);
        Instant ahora = clock.instant();
        Duration[] espera = {Duration.ZERO};
        if (entradas.computeIfPresent(clave, (k, actual) -> reservarEn(actual, ahora, espera)) == null) {
            synchronized (altas) {
                if (!entradas.containsKey(clave) && entradas.size() >= propiedades.maxEntradas()) {
                    liberarLugar(ahora);
                }
                entradas.compute(clave, (k, actual) -> reservarEn(actual, ahora, espera));
            }
        }
        return new Reserva(espera[0], espera[0].isZero() ? ahora : null);
    }

    /** La sesion se abrio: el par empieza de cero. */
    public void acierto(String correo, String ip) {
        entradas.remove(clave(correo, ip));
    }

    /**
     * El login no llego a decidir si la contrasena era buena: se quita el intento que esa peticion
     * reservo, una sola ocurrencia de ese instante. Si ya no esta (la entrada se borro con un acierto,
     * vencio o el tope la descarto) no se quita nada.
     */
    public void devolver(String correo, String ip, Instant intento) {
        entradas.computeIfPresent(clave(correo, ip), (k, actual) -> {
            List<Instant> restantes = new ArrayList<>(actual.intentos());
            if (!restantes.remove(intento)) {
                return actual;
            }
            return restantes.isEmpty() ? null : new Entrada(List.copyOf(restantes));
        });
    }

    /** Los pares que se recuerdan ahora. */
    int tamano() {
        return entradas.size();
    }

    private Entrada reservarEn(Entrada actual, Instant ahora, Duration[] espera) {
        List<Instant> vigentes = actual == null ? List.of() : actual.intentos();
        if (vigentes.size() >= propiedades.maxFallos()) {
            Instant libre = actual.ultimo().plus(propiedades.ventana());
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

    /** Con el mapa en el tope: primero los pares vencidos y, si ninguno lo estaba, el del intento mas antiguo. */
    private void liberarLugar(Instant ahora) {
        entradas.entrySet().removeIf(par -> vencido(par.getValue().ultimo(), ahora));
        if (entradas.size() >= propiedades.maxEntradas()) {
            entradas.entrySet().stream()
                    .min(Comparator.comparing(par -> par.getValue().ultimo()))
                    .ifPresent(par -> entradas.remove(par.getKey()));
        }
    }

    private boolean vencido(Instant intento, Instant ahora) {
        return !intento.plus(propiedades.ventana()).isAfter(ahora);
    }

    /** El SHA-256 del par: cada entrada pesa lo mismo, mida lo que mida el correo, y el mapa no retiene correos. */
    private static String clave(String correo, String ip) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(correo.getBytes(StandardCharsets.UTF_8));
            digest.update(SEPARADOR);
            digest.update(ip.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("El JDK no trae SHA-256", e);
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
