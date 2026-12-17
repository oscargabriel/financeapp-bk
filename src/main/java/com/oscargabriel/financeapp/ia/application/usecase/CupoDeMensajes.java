package com.oscargabriel.financeapp.ia.application.usecase;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DemasiadasPeticionesException;
import com.oscargabriel.financeapp.ia.application.config.CupoDeMensajesProperties;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class CupoDeMensajes {

    private static final Duration MINUTO = Duration.ofMinutes(1);
    private static final Duration DIA = Duration.ofHours(24);

    private final Clock reloj;
    private final CupoDeMensajesProperties propiedades;
    private final ConcurrentHashMap<UUID, List<Instant>> historiales = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> mayorInstanteObservado = new AtomicReference<>(Instant.MIN);
    /** Serializa solo el desalojo/alta de usuarios nuevos sin bloquear a usuarios existentes. */
    private final ReentrantLock altaLock = new ReentrantLock();

    public void admitir(UUID usuario) {
        Instant[] momento = {null};
        Instant[] rechazo = {null};

        List<Instant> actualizado = historiales.computeIfPresent(usuario,
                (id, actual) -> registrarAlInstante(actual, momento, rechazo));
        if (actualizado != null) {
            if (rechazo[0] != null) {
                throw cupoAgotado(momento[0], rechazo[0]);
            }
            return;
        }

        altaLock.lock();
        try {
            liberarLugar(usuario, observarInstante().minus(DIA));
            historiales.compute(usuario, (id, actual) -> registrarAlInstante(actual, momento, rechazo));
        } finally {
            altaLock.unlock();
        }
        if (rechazo[0] != null) {
            throw cupoAgotado(momento[0], rechazo[0]);
        }
    }

    private List<Instant> registrarAlInstante(List<Instant> actual, Instant[] momento, Instant[] rechazo) {
        Instant ahora = observarInstante();
        momento[0] = ahora;
        return registrar(actual, ahora, ahora.minus(DIA), rechazo);
    }

    private Instant observarInstante() {
        Instant lectura = reloj.instant();
        return mayorInstanteObservado.accumulateAndGet(lectura,
                (actual, nuevo) -> nuevo.isAfter(actual) ? nuevo : actual);
    }

    private void liberarLugar(UUID usuario, Instant haceUnDia) {
        for (Map.Entry<UUID, List<Instant>> entrada : historiales.entrySet()) {
            List<Instant> lista = entrada.getValue();
            if (lista.isEmpty() || !lista.getLast().isAfter(haceUnDia)) {
                historiales.remove(entrada.getKey(), lista);
            }
        }
        while (!historiales.containsKey(usuario) && historiales.size() >= propiedades.cupoMaxEntradas()) {
            Optional<Map.Entry<UUID, List<Instant>>> candidata = historiales.entrySet().stream()
                    .min(Comparator.comparing(entrada -> entrada.getValue().getLast()));
            if (candidata.isEmpty()) {
                break;
            }
            Map.Entry<UUID, List<Instant>> entrada = candidata.get();
            historiales.remove(entrada.getKey(), entrada.getValue());
        }
    }

    private List<Instant> registrar(List<Instant> actual, Instant ahora, Instant haceUnDia, Instant[] rechazo) {
        rechazo[0] = null;
        List<Instant> base = actual == null ? List.of() : actual;
        int vencidos = 0;
        while (vencidos < base.size() && !base.get(vencidos).isAfter(haceUnDia)) {
            vencidos++;
        }
        List<Instant> vigentes = vencidos == 0 ? base : base.subList(vencidos, base.size());

        Instant libreMinuto = siguientePlaza(vigentes, propiedades.mensajesPorMinuto(), MINUTO);
        Instant libreDia = siguientePlaza(vigentes, propiedades.mensajesPor24Horas(), DIA);
        Instant libre = libreMinuto.isAfter(libreDia) ? libreMinuto : libreDia;
        if (libre.isAfter(ahora)) {
            rechazo[0] = libre;
            return vencidos == 0 ? base : List.copyOf(vigentes);
        }

        List<Instant> nuevo = new ArrayList<>(vigentes.size() + 1);
        nuevo.addAll(vigentes);
        nuevo.add(ahora);
        return List.copyOf(nuevo);
    }

    private static DemasiadasPeticionesException cupoAgotado(Instant ahora, Instant libre) {
        return new DemasiadasPeticionesException("error.asistente.cupo-agotado", "data",
                Duration.between(ahora, libre));
    }

    private static Instant siguientePlaza(List<Instant> historial, int tope, Duration ventana) {
        int indice = historial.size() - tope;
        return indice < 0 ? Instant.MIN : historial.get(indice).plus(ventana);
    }
}
