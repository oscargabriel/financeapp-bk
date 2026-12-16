package com.oscargabriel.financeapp.reportes.domain.port.out;

import java.time.LocalDate;
import java.util.UUID;

import com.oscargabriel.financeapp.reportes.domain.model.MovimientosDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.PreferenciasDelResumen;

import reactor.core.publisher.Mono;

/**
 * Las preferencias del usuario y los ingresos y gastos confirmados en el rango, con el dia cortado en su zona, y su
 * moneda base. Lo cumple un adaptador de puente: el modulo no conoce de donde salen.
 */
public interface DatosDelResumenPort {

    Mono<PreferenciasDelResumen> preferencias(UUID usuario);

    Mono<MovimientosDelResumen> movimientos(UUID usuario, LocalDate desde, LocalDate hasta);
}
