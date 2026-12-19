package com.oscargabriel.financeapp.reportes.application.usecase;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.reportes.domain.model.DatosDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.PdfGenerado;
import com.oscargabriel.financeapp.reportes.domain.model.ResumenGeneral;
import com.oscargabriel.financeapp.reportes.domain.port.in.ReportePdfPort;
import com.oscargabriel.financeapp.reportes.domain.port.out.DatosDelResumenPort;
import com.oscargabriel.financeapp.reportes.domain.port.out.GeneradorDePdfPort;

import lombok.AllArgsConstructor;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
@AllArgsConstructor
public class ReportePdfUseCase implements ReportePdfPort {

    private static final LocalDate FECHA_MINIMA = LocalDate.of(2000, 1, 1);

    private final DatosDelResumenPort datos;
    private final GeneradorDePdfPort generador;
    private final TextoTraducidoPort textos;
    private final Clock clock;

    @Override
    public Mono<PdfGenerado> resumen(UUID usuario, LocalDate desde, LocalDate hasta, Locale idioma) {
        return Mono.defer(() -> {
            if (desde.isAfter(hasta)) {
                return Mono.error(new DomainException(ErrorCategory.INVALID_INPUT, List.of(DomainError.of(
                        ErrorCodes.VALIDATION_ERROR.getCode(), "error.reporte.fecha-inicial-posterior", "from", desde,
                        hasta))));
            }
            if (desde.isBefore(FECHA_MINIMA)) {
                return Mono.error(new DomainException(ErrorCategory.INVALID_INPUT, List.of(DomainError.of(
                        ErrorCodes.VALIDATION_ERROR.getCode(), "error.reporte.fecha-inicial-minima", "from", desde,
                        FECHA_MINIMA))));
            }
            return datos.preferencias(usuario).flatMap(pref -> {
                LocalDate maximo = clock.instant().atZone(pref.zona()).toLocalDate().plusYears(1);
                if (hasta.isAfter(maximo)) {
                    return Mono.error(new DomainException(ErrorCategory.INVALID_INPUT, List.of(DomainError.of(
                            ErrorCodes.VALIDATION_ERROR.getCode(), "error.reporte.fecha-final-maxima", "to", hasta,
                            maximo))));
                }
                return datos.movimientos(usuario, desde, hasta).flatMap(movs -> Mono.fromCallable(() -> {
                    DatosDelResumen d = new DatosDelResumen(movs.monedaBase(), pref.zona(), pref.fechas(),
                            pref.numeros(), movs.movimientos());
                    TextosDelResumen traducidos = new TextosDelResumen(textos, idioma, d.fechas(), d.numeros());
                    return new PdfGenerado(traducidos.archivo(desde, hasta),
                            generador.resumen(traducidos.vista(ResumenGeneral.de(desde, hasta, d))));
                }).subscribeOn(Schedulers.boundedElastic()));
            });
        });
    }
}
