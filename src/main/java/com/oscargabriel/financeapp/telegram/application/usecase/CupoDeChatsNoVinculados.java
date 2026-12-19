package com.oscargabriel.financeapp.telegram.application.usecase;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class CupoDeChatsNoVinculados {

    private static final int MAX_MENSAJES_POR_MINUTO = 5;
    private static final Duration VENTANA = Duration.ofMinutes(1);
    private static final int MAX_ENTRADAS = 1000;

    private final Clock reloj;
    private final ConcurrentHashMap<Long, List<Instant>> historiales = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> mayorInstanteObservado = new AtomicReference<>(Instant.MIN);
    /** Serializa solo el desalojo/alta de chats nuevos sin bloquear a los existentes. */
    private final ReentrantLock altaLock = new ReentrantLock();

    public boolean estaLimitado(long chatId) {
        List<Instant> historial = historiales.get(chatId);
        if (historial == null) {
            return false;
        }
        Instant haceUnMinuto = observarInstante().minus(VENTANA);
        int vigentes = 0;
        for (Instant marca : historial) {
            if (marca.isAfter(haceUnMinuto)) {
                vigentes++;
            }
        }
        return vigentes >= MAX_MENSAJES_POR_MINUTO;
    }

    public boolean admitir(long chatId) {
        boolean[] admitido = {false};

        List<Instant> actualizado = historiales.computeIfPresent(chatId,
                (id, actual) -> registrarAlInstante(actual, admitido));
        if (actualizado != null) {
            return admitido[0];
        }

        altaLock.lock();
        try {
            liberarLugar(chatId, observarInstante().minus(VENTANA));
            historiales.compute(chatId, (id, actual) -> registrarAlInstante(actual, admitido));
        } finally {
            altaLock.unlock();
        }
        return admitido[0];
    }

    public void limpiar(long chatId) {
        historiales.remove(chatId);
    }

    public void reiniciar() {
        historiales.clear();
        mayorInstanteObservado.set(Instant.MIN);
    }

    private List<Instant> registrarAlInstante(List<Instant> actual, boolean[] admitido) {
        Instant ahora = observarInstante();
        return registrar(actual, ahora, ahora.minus(VENTANA), admitido);
    }

    private Instant observarInstante() {
        Instant lectura = reloj.instant();
        return mayorInstanteObservado.accumulateAndGet(lectura,
                (actual, nuevo) -> nuevo.isAfter(actual) ? nuevo : actual);
    }

    private void liberarLugar(long chatId, Instant haceUnMinuto) {
        for (Map.Entry<Long, List<Instant>> entrada : historiales.entrySet()) {
            List<Instant> lista = entrada.getValue();
            if (!lista.getLast().isAfter(haceUnMinuto)) {
                historiales.remove(entrada.getKey(), lista);
            }
        }
        while (!historiales.containsKey(chatId) && historiales.size() >= MAX_ENTRADAS) {
            Optional<Map.Entry<Long, List<Instant>>> candidata = historiales.entrySet().stream()
                    .min(Comparator.comparing(entrada -> entrada.getValue().getLast()));
            if (candidata.isEmpty()) {
                break;
            }
            Map.Entry<Long, List<Instant>> entrada = candidata.get();
            historiales.remove(entrada.getKey(), entrada.getValue());
        }
    }

    private List<Instant> registrar(List<Instant> actual, Instant ahora, Instant haceUnMinuto, boolean[] admitido) {
        List<Instant> base = actual == null ? List.of() : actual;
        int vencidos = 0;
        while (vencidos < base.size() && !base.get(vencidos).isAfter(haceUnMinuto)) {
            vencidos++;
        }
        List<Instant> vigentes = vencidos == 0 ? base : base.subList(vencidos, base.size());
        if (vigentes.size() >= MAX_MENSAJES_POR_MINUTO) {
            admitido[0] = false;
            return vencidos == 0 ? base : List.copyOf(vigentes);
        }
        admitido[0] = true;
        List<Instant> nuevo = new ArrayList<>(vigentes.size() + 1);
        nuevo.addAll(vigentes);
        nuevo.add(ahora);
        return List.copyOf(nuevo);
    }
}
