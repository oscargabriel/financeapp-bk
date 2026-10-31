package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.application.config.TasasProperties;

import lombok.AllArgsConstructor;

/**
 * Cuando se puede volver a consultar al proveedor de tasas (design.md de FA-121): una consulta exitosa
 * por dia de la app, y tras un fallo, esperar el intervalo. Vive en memoria: un reinicio lo borra.
 */
@Component
@AllArgsConstructor
public class ConsultasAlProveedor {

    private record Intentos(LocalDate diaExitoso, Instant ultimoFallo) {
    }

    private final Clock clock;
    private final TasasProperties tasas;
    private final AtomicReference<Intentos> intentos = new AtomicReference<>(new Intentos(null, null));

    public boolean sePuedeConsultar() {
        Intentos actuales = intentos.get();
        boolean exitosaHoy = LocalDate.now(clock).equals(actuales.diaExitoso());
        boolean esperando = actuales.ultimoFallo() != null
                && clock.instant().isBefore(actuales.ultimoFallo().plus(tasas.reintentoTrasFallo()));
        return !exitosaHoy && !esperando;
    }

    public void anotarExito() {
        LocalDate hoy = LocalDate.now(clock);
        intentos.updateAndGet(previos -> new Intentos(hoy, previos.ultimoFallo()));
    }

    public void anotarFallo() {
        Instant ahora = clock.instant();
        intentos.updateAndGet(previos -> new Intentos(previos.diaExitoso(), ahora));
    }
}
