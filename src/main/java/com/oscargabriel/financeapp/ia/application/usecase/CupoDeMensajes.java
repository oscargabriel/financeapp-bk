package com.oscargabriel.financeapp.ia.application.usecase;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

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
    // El orden de la última admisión permite retirar solo los historiales vencidos.
    private final LinkedHashMap<UUID, List<Instant>> historiales = new LinkedHashMap<>();
    private Instant mayorInstanteObservado = Instant.MIN;

    public synchronized void admitir(UUID usuario) {
        Instant ahora = observarInstante();
        Instant haceUnDia = ahora.minus(DIA);
        while (!historiales.isEmpty() && !historiales.firstEntry().getValue().getLast().isAfter(haceUnDia)) {
            historiales.pollFirstEntry();
        }

        List<Instant> historial = historiales.computeIfAbsent(usuario, id -> new ArrayList<>());
        int vencidos = 0;
        while (vencidos < historial.size() && !historial.get(vencidos).isAfter(haceUnDia)) {
            vencidos++;
        }
        historial.subList(0, vencidos).clear();

        Instant libreMinuto = siguientePlaza(historial, propiedades.mensajesPorMinuto(), MINUTO);
        Instant libreDia = siguientePlaza(historial, propiedades.mensajesPor24Horas(), DIA);
        Instant libre = libreMinuto.isAfter(libreDia) ? libreMinuto : libreDia;
        if (libre.isAfter(ahora)) {
            throw new DemasiadasPeticionesException("error.asistente.cupo-agotado", "data", Duration.between(ahora, libre));
        }

        historial.add(ahora);
        historiales.putLast(usuario, historial);
    }

    private Instant observarInstante() {
        Instant lectura = reloj.instant();
        if (lectura.isAfter(mayorInstanteObservado)) {
            mayorInstanteObservado = lectura;
        }
        return mayorInstanteObservado;
    }

    private static Instant siguientePlaza(List<Instant> historial, int tope, Duration ventana) {
        int indice = historial.size() - tope;
        return indice < 0 ? Instant.MIN : historial.get(indice).plus(ventana);
    }
}
