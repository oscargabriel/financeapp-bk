package com.oscargabriel.financeapp.reportes.domain.port.out;

import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen;

import reactor.core.publisher.Mono;

/** Dibuja una vista ya traducida y formateada y entrega los bytes del PDF. */
public interface GeneradorDePdfPort {

    Mono<byte[]> resumen(VistaDelResumen vista);
}
