package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.core.domain.model.Language;
import com.oscargabriel.financeapp.core.domain.model.ProfileChanges;
import com.oscargabriel.financeapp.core.domain.model.ProfileWithPlan;
import com.oscargabriel.financeapp.core.domain.model.UpdatePreferencesCommand;
import com.oscargabriel.financeapp.core.domain.model.UsdRate;
import com.oscargabriel.financeapp.core.domain.model.UserProfile;
import com.oscargabriel.financeapp.core.domain.port.in.PreferencePort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolveExchangeRatePort;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import reactor.core.publisher.Mono;

@Service
@AllArgsConstructor
public class PreferenceUseCase implements PreferencePort {

    private final UserRepositoryPort usuarios;
    private final CurrencyQueryPort monedas;
    private final ResolveExchangeRatePort tasas;
    private final ResolvePlanPort planes;
    private final Clock clock;

    /**
     * El formato ya viene validado por UpdatePreferencesRequest; aqui queda lo que necesita la base: la moneda
     * activa y, al final, la tasa, la unica que puede salir al proveedor. Se guarda con la misma sentencia del
     * perfil, que solo escribe lo que difiere del perfil leido (design.md de FIN-255, decision 2). No avisa a
     * Telegram: una preferencia no cambia el celular, asi que no se desvincula ningun chat (decision 3).
     */
    @Override
    public Mono<ProfileWithPlan> update(UUID userId, UpdatePreferencesCommand command) {
        return Mono.defer(() -> usuarios.findActiveProfile(userId))
                .switchIfEmpty(Mono.error(UserUseCase::usuarioNoActivo))
                .flatMap(actual -> {
                    UserProfile nuevo = aplicar(actual, command);
                    boolean otraMoneda = !nuevo.baseCurrencyCode().equals(actual.baseCurrencyCode());
                    Mono<Void> moneda = otraMoneda ? monedaActiva(nuevo.baseCurrencyCode()) : Mono.empty();
                    Mono<Void> tasa = otraMoneda ? Mono.defer(() -> tasaDeHoy(nuevo.baseCurrencyCode())) : Mono.empty();
                    return moneda.then(tasa)
                            .then(Mono.defer(() -> usuarios.updateProfile(userId, ProfileChanges.between(actual, nuevo))))
                            .flatMap(guardado -> conPlan(userId, guardado.profile()));
                });
    }

    /** El plan se resuelve con el puerto del core despues de guardar el perfil (FIN-31, decision 5). */
    private Mono<ProfileWithPlan> conPlan(UUID userId, UserProfile perfil) {
        return planes.effective(userId).map(plan -> new ProfileWithPlan(perfil, plan));
    }

    private static UserProfile aplicar(UserProfile actual, UpdatePreferencesCommand command) {
        return new UserProfile(
                actual.id(),
                actual.email(),
                actual.firstName(),
                actual.lastName(),
                actual.phone(),
                command.baseCurrencyCode() == null
                        ? actual.baseCurrencyCode()
                        : command.baseCurrencyCode().trim().toUpperCase(),
                actual.timezone(),
                command.language() == null ? actual.language() : Language.of(command.language()),
                command.dateFormat() == null ? actual.dateFormat() : DateFormat.of(command.dateFormat()),
                command.numberFormat() == null ? actual.numberFormat() : NumberFormat.of(command.numberFormat()),
                actual.hasPassword(),
                actual.googleLinked(),
                actual.telegramLinked());
    }

    private Mono<Void> monedaActiva(String moneda) {
        return monedas.exists(moneda)
                .filter(Boolean::booleanValue)
                .switchIfEmpty(Mono.error(() -> new DomainException(ErrorCategory.INVALID_INPUT,
                        ErrorCodes.VALIDATION_ERROR, "error.moneda.no-activa",
                        "baseCurrencyCode")))
                .then();
    }

    /**
     * Sin ninguna tasa USD→moneda los totales de la persona saldrian en null: finance.in_currency no tiene con
     * que convertir. resolve ya pide la de hoy al proveedor si falta, con su limite de consultas; solo importa
     * que quede alguna fila, porque cada movimiento usa la de su fecha.
     */
    private Mono<Void> tasaDeHoy(String moneda) {
        return tasas.resolve(UsdRate.USD, moneda, LocalDate.now(clock))
                .onErrorMap(PreferenceUseCase::sinTasa)
                .then();
    }

    /** El mismo 502 que el alta de movimientos sin tasa (ConversorDeMontos): el proveedor no respondio. */
    private static Throwable sinTasa(Throwable error) {
        return error instanceof DomainException e && e.getCategory() == ErrorCategory.NOT_FOUND
                ? new DomainException(ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR,
                        "error.tasa.sin-tasa-moneda-nueva", "server", error)
                : error;
    }
}
