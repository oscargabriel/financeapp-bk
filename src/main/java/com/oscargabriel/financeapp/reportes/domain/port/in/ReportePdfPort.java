package com.oscargabriel.financeapp.reportes.domain.port.in;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

import com.oscargabriel.financeapp.reportes.domain.model.PdfGenerado;

import reactor.core.publisher.Mono;

/** Los PDF que el modulo genera: una operacion por reporte. */
public interface ReportePdfPort {

    /** El resumen general de ingresos y gastos del rango, ambos dias inclusivos, en el idioma pedido. */
    Mono<PdfGenerado> resumen(UUID usuario, LocalDate desde, LocalDate hasta, Locale idioma);
}
