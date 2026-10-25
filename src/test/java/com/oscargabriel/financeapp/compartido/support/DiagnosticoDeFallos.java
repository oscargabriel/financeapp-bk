package com.oscargabriel.financeapp.compartido.support;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.extension.BeforeTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestExecutionExceptionHandler;
import org.opentest4j.TestAbortedException;

/**
 * Se registra sola para toda la suite (autodeteccion de JUnit). Envuelve la excepcion de cada test que
 * falla en un AssertionError con los tiempos del test y, ante un TimeoutException, un volcado de hilos:
 * con eso un fallo como el de FIN-143 dice si se detuvo el proceso, fue el GC o se colgo un request.
 * No lee variables de entorno, propiedades ni argumentos de la JVM.
 */
public class DiagnosticoDeFallos implements BeforeTestExecutionCallback, TestExecutionExceptionHandler {

    private final VigiaDePausas vigia;
    private long inicioNanos;
    private long pausasAlInicio;
    private long msDeGcAlInicio;

    public DiagnosticoDeFallos() {
        this(VigiaDePausas.compartido());
    }

    DiagnosticoDeFallos(VigiaDePausas vigia) {
        this.vigia = vigia;
    }

    @Override
    public void beforeTestExecution(ExtensionContext context) {
        pausasAlInicio = pausasDeGc();
        msDeGcAlInicio = msDeGc();
        vigia.reiniciar();
        inicioNanos = System.nanoTime();
    }

    @Override
    public void handleTestExecutionException(ExtensionContext context, Throwable original) throws Throwable {
        if (original instanceof TestAbortedException) {
            throw original;
        }
        StringBuilder mensaje = new StringBuilder(diagnostico());
        if (hayTimeout(original)) {
            mensaje.append(System.lineSeparator()).append("Volcado de hilos:").append(System.lineSeparator());
            for (ThreadInfo hilo : ManagementFactory.getThreadMXBean().dumpAllThreads(false, false)) {
                mensaje.append(hilo);
            }
        }
        throw new AssertionError(mensaje.toString(), original);
    }

    private String diagnostico() {
        long duracionMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicioNanos);
        long jvmMs = ManagementFactory.getRuntimeMXBean().getUptime();
        return "[diagnostico FIN-143] duracion=%d ms jvm=%d ms gc=%d pausas, %d ms vigia=%d ms".formatted(
                duracionMs, jvmMs, pausasDeGc() - pausasAlInicio, msDeGc() - msDeGcAlInicio, vigia.maximoMs());
    }

    private static boolean hayTimeout(Throwable error) {
        for (Throwable actual = error; actual != null; actual = actual.getCause()) {
            if (actual instanceof TimeoutException) {
                return true;
            }
            if (actual.getCause() == actual) {
                return false;
            }
        }
        return false;
    }

    private static long pausasDeGc() {
        return recolectores().stream().mapToLong(GarbageCollectorMXBean::getCollectionCount)
                .filter(n -> n >= 0).sum();
    }

    private static long msDeGc() {
        return recolectores().stream().mapToLong(GarbageCollectorMXBean::getCollectionTime)
                .filter(n -> n >= 0).sum();
    }

    private static List<GarbageCollectorMXBean> recolectores() {
        return ManagementFactory.getGarbageCollectorMXBeans();
    }
}
