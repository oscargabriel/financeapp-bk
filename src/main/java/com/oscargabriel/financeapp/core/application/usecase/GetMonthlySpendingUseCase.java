package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.core.domain.model.MonthRange;
import com.oscargabriel.financeapp.core.domain.model.MonthlySpending;
import com.oscargabriel.financeapp.core.domain.port.in.GetMonthlySpendingPort;
import com.oscargabriel.financeapp.core.domain.port.out.MonthlySpendingQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import reactor.core.publisher.Flux;

@Service
@AllArgsConstructor
public class GetMonthlySpendingUseCase implements GetMonthlySpendingPort {

    private final MonthlySpendingQueryPort query;
    private final UserRepositoryPort usuarios;
    private final Clock clock;
    private final SeriesAlDia alDia;

    /**
     * El defer mantiene el contrato reactivo: un rango invalido sale como senal de error del Flux,
     * no como excepcion lanzada al ensamblar la cadena. Las series se ponen al dia despues de validar:
     * una peticion invalida no escribe nada (FA-107).
     */
    @Override
    public Flux<MonthlySpending> get(UUID userId, YearMonth from, YearMonth to) {
        return Flux.defer(() -> {
            validarReglasLocales(from, to);
            return ZonaDelUsuario.de(usuarios, userId).flatMapMany(zona -> {
                YearMonth mesActual = YearMonth.from(clock.instant().atZone(zona));
                MonthRange rango = resolveRange(from, to, mesActual);
                YearMonth maximo = mesActual.plusYears(1);
                if (rango.to().isAfter(maximo)) {
                    return Flux.error(invalido("error.rango.mes-final-maximo", "to", rango.to(), maximo));
                }
                return alDia.ponerAlDia(userId)
                        .thenMany(Flux.defer(() -> query.findByUserAndRange(userId, rango)));
            });
        });
    }

    private static void validarReglasLocales(YearMonth from, YearMonth to) {
        if (from == null) {
            if (to != null && to.isBefore(MonthRange.MES_MINIMO)) {
                throw invalido("error.rango.mes-final-minimo", "to", to, MonthRange.MES_MINIMO);
            }
            return;
        }
        if (to != null) {
            resolveRange(from, to, to);
            return;
        }
        if (from.isBefore(MonthRange.MES_MINIMO)) {
            throw DomainException.de(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, "from",
                    new ArgumentoInvalidoException("error.rango.mes-inicial-minimo", from, MonthRange.MES_MINIMO));
        }
    }

    private static MonthRange resolveRange(YearMonth from, YearMonth to, YearMonth currentMonth) {
        try {
            return MonthRange.resolve(from, to, currentMonth);
        } catch (ArgumentoInvalidoException e) {
            throw DomainException.de(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, "from", e);
        }
    }

    private static DomainException invalido(String clave, String campo, Object... argumentos) {
        return new DomainException(ErrorCategory.INVALID_INPUT, List.of(
                DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(), clave, campo, argumentos)));
    }
}
