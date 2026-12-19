package com.oscargabriel.financeapp.telegram.infrastructure.adapter.out.persistence;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.r2dbc.core.DatabaseClient.GenericExecuteSpec;
import org.springframework.r2dbc.core.FetchSpec;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class TelegramUpdateR2dbcAdapterTest {

    private static final Instant INICIO = Instant.parse("2026-12-19T12:00:00Z");

    private final DatabaseClient databaseClient = mock(DatabaseClient.class);
    private final GenericExecuteSpec insertSpec = mock(GenericExecuteSpec.class);
    private final GenericExecuteSpec deleteSpec = mock(GenericExecuteSpec.class);
    @SuppressWarnings("unchecked")
    private final FetchSpec<Map<String, Object>> insertFetch = mock(FetchSpec.class);
    @SuppressWarnings("unchecked")
    private final FetchSpec<Map<String, Object>> deleteFetch = mock(FetchSpec.class);
    private final Clock reloj = mock(Clock.class);

    private TelegramUpdateR2dbcAdapter adapter;

    @BeforeEach
    void configurar() {
        when(reloj.instant()).thenReturn(INICIO);
        lenient().when(databaseClient.sql(argThat((String sql) -> sql != null && sql.contains("INSERT"))))
                .thenReturn(insertSpec);
        lenient().when(databaseClient.sql(argThat((String sql) -> sql != null && sql.contains("DELETE"))))
                .thenReturn(deleteSpec);
        lenient().when(insertSpec.bind(eq("updateId"), anyLong())).thenReturn(insertSpec);
        lenient().when(insertSpec.fetch()).thenReturn(insertFetch);
        lenient().when(deleteSpec.fetch()).thenReturn(deleteFetch);
        lenient().when(insertFetch.rowsUpdated()).thenReturn(Mono.just(1L));
        lenient().when(deleteFetch.rowsUpdated()).thenReturn(Mono.just(0L));

        adapter = new TelegramUpdateR2dbcAdapter(databaseClient, reloj);
    }

    @Test
    void dosLlamadasDentroDeLaMismaHoraEjecutanDosInsertYUnSoloDelete() {
        StepVerifier.create(adapter.primeraVez(101L)).expectNext(true).verifyComplete();

        when(reloj.instant()).thenReturn(INICIO.plus(Duration.ofMinutes(30)));
        StepVerifier.create(adapter.primeraVez(102L)).expectNext(true).verifyComplete();

        verify(insertFetch, times(2)).rowsUpdated();
        verify(deleteFetch, times(1)).rowsUpdated();
    }

    @Test
    void trasAvanzarUnaHoraVuelveAPurgar() {
        StepVerifier.create(adapter.primeraVez(101L)).expectNext(true).verifyComplete();

        when(reloj.instant()).thenReturn(INICIO.plus(Duration.ofHours(1)).minusSeconds(1));
        StepVerifier.create(adapter.primeraVez(102L)).expectNext(true).verifyComplete();
        verify(deleteFetch, times(1)).rowsUpdated();

        when(reloj.instant()).thenReturn(INICIO.plus(Duration.ofHours(1)));
        StepVerifier.create(adapter.primeraVez(103L)).expectNext(true).verifyComplete();
        verify(deleteFetch, times(2)).rowsUpdated();
    }

    @Test
    void unErrorEnDeleteNoFallaPrimeraVez() {
        when(deleteFetch.rowsUpdated()).thenReturn(Mono.error(new IllegalStateException("fallo de purga")));

        StepVerifier.create(adapter.primeraVez(101L)).expectNext(true).verifyComplete();
    }

    @Test
    void unUpdateIdDuplicadoDevuelveFalse() {
        when(insertFetch.rowsUpdated()).thenReturn(Mono.just(0L));

        StepVerifier.create(adapter.primeraVez(101L)).expectNext(false).verifyComplete();
    }

    @Test
    void unErrorEnInsertPropagaElFalloSinEjecutarDelete() {
        when(insertFetch.rowsUpdated()).thenReturn(Mono.error(new IllegalStateException("base caida")));

        StepVerifier.create(adapter.primeraVez(101L)).expectError(IllegalStateException.class).verify();
        verify(deleteFetch, times(0)).rowsUpdated();
    }
}
