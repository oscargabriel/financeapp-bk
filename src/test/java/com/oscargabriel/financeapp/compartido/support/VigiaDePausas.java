package com.oscargabriel.financeapp.compartido.support;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Un hilo daemon que duerme 100 ms en bucle y anota cuanto se atraso al despertar. Si el proceso o la
 * VM se detienen, el atraso aparece aqui aunque ningun test lo haya causado (FIN-143).
 */
public class VigiaDePausas {

    private static final long PERIODO_NANOS = TimeUnit.MILLISECONDS.toNanos(100);
    private static final VigiaDePausas COMPARTIDO = new VigiaDePausas();
    private static boolean arrancado;

    private final AtomicLong maximoNanos = new AtomicLong();

    VigiaDePausas() {
    }

    public static synchronized VigiaDePausas compartido() {
        if (!arrancado) {
            arrancado = true;
            Thread hilo = new Thread(COMPARTIDO::vigilar, "vigia-de-pausas");
            hilo.setDaemon(true);
            hilo.start();
        }
        return COMPARTIDO;
    }

    void anotar(long retrasoNanos) {
        maximoNanos.accumulateAndGet(retrasoNanos, Math::max);
    }

    void reiniciar() {
        maximoNanos.set(0);
    }

    long maximoMs() {
        return TimeUnit.NANOSECONDS.toMillis(maximoNanos.get());
    }

    private void vigilar() {
        while (true) {
            long antes = System.nanoTime();
            try {
                TimeUnit.NANOSECONDS.sleep(PERIODO_NANOS);
            } catch (InterruptedException e) {
                return;
            }
            anotar(System.nanoTime() - antes - PERIODO_NANOS);
        }
    }
}
