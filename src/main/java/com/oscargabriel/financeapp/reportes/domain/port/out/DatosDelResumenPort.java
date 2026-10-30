package com.oscargabriel.financeapp.reportes.domain.port.out;

import java.time.LocalDate;
import java.util.UUID;

import com.oscargabriel.financeapp.reportes.domain.model.DatosDelResumen;

import reactor.core.publisher.Mono;

/**
 * Los ingresos y gastos confirmados del usuario en el rango, con el dia cortado en su zona, y su moneda base. Lo
 * cumple un adaptador de puente: el modulo no conoce de donde salen.
 */
public interface DatosDelResumenPort {

    Mono<DatosDelResumen> datos(UUID usuario, LocalDate desde, LocalDate hasta);
}
