package com.oscargabriel.financeapp.reportes.application.usecase;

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
import com.oscargabriel.financeapp.reportes.domain.model.PdfGenerado;
import com.oscargabriel.financeapp.reportes.domain.model.ResumenGeneral;
import com.oscargabriel.financeapp.reportes.domain.port.in.ReportePdfPort;
import com.oscargabriel.financeapp.reportes.domain.port.out.DatosDelResumenPort;
import com.oscargabriel.financeapp.reportes.domain.port.out.GeneradorDePdfPort;

import lombok.AllArgsConstructor;
import reactor.core.publisher.Mono;

@Service
@AllArgsConstructor
public class ReportePdfUseCase implements ReportePdfPort {

    private final DatosDelResumenPort datos;
    private final GeneradorDePdfPort generador;
    private final TextoTraducidoPort textos;

    @Override
    public Mono<PdfGenerado> resumen(UUID usuario, LocalDate desde, LocalDate hasta, Locale idioma) {
        return Mono.defer(() -> {
            if (desde.isAfter(hasta)) {
                throw new DomainException(ErrorCategory.INVALID_INPUT, List.of(DomainError.of(
                        ErrorCodes.VALIDATION_ERROR.getCode(), "error.reporte.fecha-inicial-posterior", "from", desde,
                        hasta)));
            }
            return datos.datos(usuario, desde, hasta).flatMap(d -> {
                TextosDelResumen traducidos = new TextosDelResumen(textos, idioma, d.fechas(), d.numeros());
                return generador.resumen(traducidos.vista(ResumenGeneral.de(desde, hasta, d)))
                        .map(pdf -> new PdfGenerado(traducidos.archivo(desde, hasta), pdf));
            });
        });
    }
}
