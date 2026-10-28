package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.core.domain.model.Currency;
import com.oscargabriel.financeapp.core.domain.model.ExchangeRate;
import com.oscargabriel.financeapp.core.domain.model.UsdRate;
import com.oscargabriel.financeapp.core.domain.port.in.ResolveExchangeRatePort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.ExchangeRateProviderPort;
import com.oscargabriel.financeapp.core.domain.port.out.ExchangeRateRepositoryPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * La tasa de un par en una fecha, contra USD (design.md de FA-120). El proveedor solo se consulta
 * para hoy o despues, cuando a una pata le falta la fila de hoy; su fallo lo deja en el log el
 * adapter, y aqui se sigue con lo guardado. ConsultasAlProveedor limita las consultas a una exitosa
 * por dia y a una por intervalo tras un fallo (FA-121).
 */
@Service
@AllArgsConstructor
public class ResolveExchangeRateUseCase implements ResolveExchangeRatePort {

    private final ExchangeRateRepositoryPort tasas;
    private final ExchangeRateProviderPort proveedor;
    private final CurrencyQueryPort monedas;
    private final ConsultasAlProveedor consultas;
    private final Clock clock;

    @Override
    public Mono<ExchangeRate> resolve(String from, String to, LocalDate date) {
        return activa(from, "from")
                .then(activa(to, "to"))
                .then(Mono.defer(() -> from.equals(to)
                        ? Mono.just(ExchangeRate.mismoPar(from, date))
                        : cruzar(from, to, date)));
    }

    @Override
    public Mono<Void> refreshToday(Collection<String> currencies) {
        return Mono.defer(() -> alDia(LocalDate.now(clock), currencies));
    }

    private Mono<Void> activa(String moneda, String campo) {
        return monedas.exists(moneda)
                .filter(Boolean::booleanValue)
                .switchIfEmpty(Mono.error(() -> new DomainException(ErrorCategory.INVALID_INPUT,
                        List.of(DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(),
                                "error.tasa.moneda-no-activa", campo, campo)))))
                .then();
    }

    private Mono<ExchangeRate> cruzar(String from, String to, LocalDate date) {
        LocalDate hoy = LocalDate.now(clock);
        Mono<Void> alDia = date.isBefore(hoy) ? Mono.empty() : alDia(hoy, List.of(from, to));
        return alDia
                .then(Mono.defer(() -> Mono.zip(pata(from, date), pata(to, date))))
                .map(patas -> ExchangeRate.cruzada(date, patas.getT1(), patas.getT2()))
                .switchIfEmpty(Mono.error(() -> new DomainException(ErrorCategory.NOT_FOUND,
                        List.of(DomainError.of(ErrorCodes.NOT_FOUND.getCode(), "error.tasa.sin-tasa", "date", from, to)))));
    }

    private Mono<UsdRate> pata(String moneda, LocalDate date) {
        return UsdRate.USD.equals(moneda) ? Mono.just(UsdRate.usd()) : tasas.findLatestFromUsd(moneda, date);
    }

    /** Consulta al proveedor una vez si a alguna moneda distinta de USD le falta la fila de hoy. */
    private Mono<Void> alDia(LocalDate hoy, Collection<String> currencies) {
        return Flux.fromIterable(currencies)
                .filter(m -> !UsdRate.USD.equals(m))
                .concatMap(moneda -> tasas.findLatestFromUsd(moneda, hoy)
                        .filter(fila -> hoy.equals(fila.rateDate()))
                        .hasElement())
                .any(deHoy -> !deHoy)
                .flatMap(falta -> falta ? guardarDelProveedor(hoy) : Mono.empty());
    }

    /**
     * Solo las monedas activas distintas de USD: la FK no admite otras, y USD→USD no es una fila. El exito
     * se anota con las filas ya guardadas: un error al guardar no impide volver a consultar (FA-121).
     */
    private Mono<Void> guardarDelProveedor(LocalDate hoy) {
        if (!consultas.sePuedeConsultar()) {
            return Mono.empty();
        }
        return proveedor.latestFromUsd()
                .doOnError(e -> consultas.anotarFallo())
                .onErrorResume(e -> Mono.empty())
                .flatMap(respuesta -> monedas.findActive()
                        .map(Currency::code)
                        .filter(codigo -> !UsdRate.USD.equals(codigo) && respuesta.containsKey(codigo))
                        .collectMap(codigo -> codigo, respuesta::get)
                        .filter(activas -> !activas.isEmpty())
                        .flatMap(activas -> tasas.saveFromUsd(hoy, activas))
                        .doOnSuccess(sinValor -> consultas.anotarExito()));
    }
}
