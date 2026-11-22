package com.oscargabriel.financeapp.core.application.usecase;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.core.domain.model.CreateInstallmentPurchaseCommand;
import com.oscargabriel.financeapp.core.domain.model.CreatedInstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.InstallmentPreview;
import com.oscargabriel.financeapp.core.domain.model.InstallmentPurchase;
import com.oscargabriel.financeapp.core.domain.model.InstallmentPurchaseView;
import com.oscargabriel.financeapp.core.domain.model.ScheduledInstallment;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UpdateInstallmentPurchaseCommand;
import com.oscargabriel.financeapp.core.domain.model.UuidV7;
import com.oscargabriel.financeapp.core.domain.port.in.InstallmentPurchasePort;
import com.oscargabriel.financeapp.core.domain.port.out.AccountQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CurrencyQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.InstallmentPurchaseRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.UserRepositoryPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@AllArgsConstructor
public class InstallmentPurchaseUseCase implements InstallmentPurchasePort {

    private final AccountQueryPort cuentas;
    private final CategoryQueryPort categorias;
    private final CurrencyQueryPort monedas;
    private final UserRepositoryPort usuarios;
    private final InstallmentPurchaseRepositoryPort compras;
    private final Clock clock;

    /** Las mismas validaciones del alta y el mismo plan, sin escribir nada. */
    @Override
    public Mono<InstallmentPreview> preview(UUID userId, CreateInstallmentPurchaseCommand compra) {
        return PlanDeCompra.de(userId, compra, cuentas, categorias, monedas, usuarios, clock)
                .map(listo -> new InstallmentPreview(listo.tarjeta().id(), compra.amount(),
                        listo.tarjeta().currencyCode(), compra.purchaseDate(), compra.installmentCount(),
                        PlanDeCompra.tasa(listo.tarjeta()), listo.cuotas(null)));
    }

    /**
     * Cada cuota es un gasto confirmado de la tarjeta, programado hasta su fecha (FA-106); las ya vencidas
     * cuentan de una vez. El resumen sale del plan: recien creada, ninguna cuota se ha editado ni borrado.
     */
    @Override
    public Mono<CreatedInstallmentPurchase> create(UUID userId, CreateInstallmentPurchaseCommand alta) {
        return PlanDeCompra.de(userId, alta, cuentas, categorias, monedas, usuarios, clock)
                .flatMap(listo -> {
                    Instant ahora = listo.ahora();
                    InstallmentPurchase compra = listo.compra(UuidV7.from(ahora), userId);
                    List<ScheduledInstallment> plan = listo.cuotas(listo.idsNuevos());
                    List<Transaction> movimientos = plan.stream().map(c -> PlanDeCompra.movimiento(compra, c)).toList();
                    return compras.save(compra, movimientos)
                            .thenReturn(new CreatedInstallmentPurchase(resumen(compra, plan, ahora), plan));
                });
    }

    /** El filtro de activas y el orden los resuelve la consulta: son las cuotas que existen hoy. */
    @Override
    public Flux<InstallmentPurchaseView> list(UUID userId) {
        return compras.findActiveByUser(userId);
    }

    /**
     * El formato y que el parche traiga algo ya los valido el request. Aqui queda que la categoria sea del
     * usuario y admita gastos. El update filtra por usuario y estado: cero filas es 404, sin lectura previa.
     */
    @Override
    public Mono<InstallmentPurchaseView> update(UUID userId, UUID purchaseId, UpdateInstallmentPurchaseCommand parche) {
        String descripcion = parche.description() == null ? null : parche.description().trim();
        return categoria(userId, parche.categoryId())
                .flatMap(categoria -> compras.update(purchaseId, userId, parche.scope(), clock.instant(),
                        descripcion, categoria.orElse(null)))
                .flatMap(actualizada -> actualizada
                        ? compras.findByIdAndUser(purchaseId, userId)
                        : Mono.<InstallmentPurchaseView>empty())
                .switchIfEmpty(Mono.error(InstallmentPurchaseUseCase::noEncontrada));
    }

    /** Una sola escritura filtrada por usuario y estado: cero filas es 404, sin una lectura previa. */
    @Override
    public Mono<Void> cancel(UUID userId, UUID purchaseId) {
        return Mono.defer(() -> compras.cancel(purchaseId, userId, clock.instant()))
                .flatMap(cancelada -> cancelada
                        ? Mono.<Void>empty()
                        : Mono.error(noEncontrada()));
    }

    private static InstallmentPurchaseView resumen(InstallmentPurchase compra, List<ScheduledInstallment> plan,
            Instant ahora) {
        List<ScheduledInstallment> futuras = plan.stream().filter(c -> c.dueAt().isAfter(ahora)).toList();
        InstallmentPurchaseView.NextInstallment proxima = futuras.stream()
                .findFirst()
                .map(c -> new InstallmentPurchaseView.NextInstallment(c.number(), c.transactionId(), c.dueAt(),
                        c.amount()))
                .orElse(null);
        return new InstallmentPurchaseView(compra, plan.size() - futuras.size(),
                futuras.stream().map(ScheduledInstallment::principal).reduce(BigDecimal.ZERO, BigDecimal::add),
                futuras.stream().map(ScheduledInstallment::amount).reduce(BigDecimal.ZERO, BigDecimal::add),
                proxima);
    }

    /** Sin categoria en el parche no hace falta leer nada del usuario. */
    private Mono<Optional<UUID>> categoria(UUID userId, String categoryId) {
        if (categoryId == null) {
            return Mono.just(Optional.empty());
        }
        return ReferenciasDelUsuario.de(userId, cuentas, categorias).map(referencias -> {
            List<DomainError> errores = new ArrayList<>();
            UUID id = referencias.categoria(categoryId, TransactionType.EXPENSE, "categoryId", errores);
            if (!errores.isEmpty()) {
                throw new DomainException(ErrorCategory.INVALID_INPUT, errores);
            }
            return Optional.of(id);
        });
    }

    /** Inexistente, ajena y cancelada dan lo mismo: distinguirlas confirmaria que el id existe. */
    private static DomainException noEncontrada() {
        return new DomainException(ErrorCategory.NOT_FOUND, List.of(
                DomainError.of(ErrorCodes.NOT_FOUND.getCode(), "error.compra.no-existe", "id")));
    }

}
