package com.oscargabriel.financeapp.puente;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.core.domain.model.ReportedTransaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionReport;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionReportPort;
import com.oscargabriel.financeapp.core.domain.port.in.UserPort;
import com.oscargabriel.financeapp.reportes.domain.model.DatosDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.MovimientoDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.TipoDelResumen;
import com.oscargabriel.financeapp.reportes.domain.port.out.DatosDelResumenPort;

import reactor.core.publisher.Mono;

/**
 * Puente reportes → core (FIN-209): pide al reporte del core los ingresos y gastos del rango, descarta los programados
 * con la regla del propio reporte y traduce cada movimiento; la zona es la del perfil del usuario.
 */
@Component
@AllArgsConstructor
public class DatosDelResumenAdapter implements DatosDelResumenPort {

    private final TransactionReportPort reportes;
    private final UserPort usuarios;

    @Override
    public Mono<DatosDelResumen> datos(UUID usuario, LocalDate desde, LocalDate hasta) {
        return Mono.zip(
                reportes.transactions(usuario, desde, hasta, Set.of(), Set.of(),
                        EnumSet.of(TransactionType.INCOME, TransactionType.EXPENSE)),
                usuarios.get(usuario))
                .map(par -> {
                    TransactionReport reporte = par.getT1();
                    List<MovimientoDelResumen> movimientos = reporte.transactions().stream()
                            .filter(t -> !reporte.scheduled(t))
                            .map(DatosDelResumenAdapter::movimiento)
                            .toList();
                    UserProfile perfil = par.getT2().profile();
                    return new DatosDelResumen(reporte.currencyCode(), ZoneId.of(perfil.timezone()),
                            perfil.dateFormat(), perfil.numberFormat(), movimientos);
                });
    }

    private static MovimientoDelResumen movimiento(ReportedTransaction t) {
        TipoDelResumen tipo = t.type() == TransactionType.INCOME ? TipoDelResumen.INGRESO : TipoDelResumen.GASTO;
        return new MovimientoDelResumen(t.occurredAt(), tipo, t.description(), t.categoryId(), t.categoryName(),
                t.accountName(), t.amountBase(), t.amount(), t.currencyCode());
    }
}
