package com.oscargabriel.financeapp.core.application.usecase;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.core.domain.model.Category;
import com.oscargabriel.financeapp.core.domain.model.CategoryScope;
import com.oscargabriel.financeapp.core.domain.model.CreateCategoryCommand;
import com.oscargabriel.financeapp.core.domain.model.NewCategory;
import com.oscargabriel.financeapp.core.domain.model.TransactionType;
import com.oscargabriel.financeapp.core.domain.model.UpdateCategoryCommand;
import com.oscargabriel.financeapp.core.domain.model.UuidV7;
import com.oscargabriel.financeapp.core.domain.port.in.CategoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryQueryPort;
import com.oscargabriel.financeapp.core.domain.port.out.CategoryRepositoryPort;
import com.oscargabriel.financeapp.core.domain.port.out.RecurrenceRepositoryPort;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@AllArgsConstructor
public class CategoryUseCase implements CategoryPort {

    private final CategoryQueryPort query;
    private final CategoryRepositoryPort categorias;
    private final RecurrenceRepositoryPort series;
    private final Clock clock;

    @Override
    public Flux<Category> list(UUID userId, CategoryScope appliesTo) {
        return Flux.defer(() -> query.findActiveByUser(userId, CategoryScope.compatiblesCon(appliesTo)));
    }

    /**
     * El formato ya viene validado por CreateCategoryRequest; aqui queda normalizar. El nombre
     * repetido lo detecta el indice unico de la base y el repositorio lo devuelve como 409.
     */
    @Override
    public Mono<Category> create(UUID userId, CreateCategoryCommand command) {
        return Mono.fromSupplier(() -> nuevaCategoria(userId, command))
                .flatMap(categorias::create);
    }

    /**
     * El formato del parche ya viene validado por UpdateCategoryRequest, incluido que ningun campo
     * enviado vaya en blanco; aqui queda aplicarlo sobre lo guardado y lo que necesita la base.
     */
    @Override
    public Mono<Category> update(UUID userId, UUID categoryId, UpdateCategoryCommand parche) {
        return categorias.findActiveByIdAndUser(categoryId, userId)
                .switchIfEmpty(Mono.error(CategoryUseCase::noEncontrada))
                .flatMap(guardada -> {
                    Category resultante = aplicar(guardada, parche);
                    List<DomainError> bloqueados = camposBloqueados(guardada, resultante);
                    if (!bloqueados.isEmpty()) {
                        return Mono.error(new DomainException(ErrorCategory.CONFLICT, bloqueados));
                    }
                    return alcanceCompatible(guardada, resultante.appliesTo())
                            .then(Mono.defer(() -> categorias.update(userId, resultante)));
                })
                .switchIfEmpty(Mono.error(CategoryUseCase::noEncontrada));
    }

    /**
     * Lee la categoria antes: inexistente, ajena o borrada es 404, y una de respaldo no se borra (FIN-144). Despues
     * mira sus series activas, que seguirian creando ocurrencias con la categoria borrada (FA-116), y por ultimo
     * hace el UPDATE filtrado por usuario, donde cero filas (borrada entre medias) tambien es 404.
     */
    @Override
    public Mono<Void> delete(UUID userId, UUID categoryId) {
        return categorias.findActiveByIdAndUser(categoryId, userId)
                .switchIfEmpty(Mono.error(CategoryUseCase::noEncontrada))
                .flatMap(guardada -> guardada.isFallback()
                        ? Mono.<Long>error(new DomainException(ErrorCategory.CONFLICT, ErrorCodes.INVALID_STATE,
                                "Una categoria de respaldo no se borra", "id"))
                        : series.countActiveByCategory(categoryId, userId))
                .flatMap(activas -> activas == 0
                        ? categorias.softDelete(categoryId, userId)
                        : Mono.error(new DomainException(ErrorCategory.CONFLICT, ErrorCodes.RESOURCE_IN_USE,
                                "La categoria la usa" + (activas == 1 ? " " : "n ")
                                        + AccountUseCase.seriesActivas(activas)
                                        + ": cancelalas o cambiales la categoria antes de borrarla",
                                "id")))
                .flatMap(borrada -> borrada
                        ? Mono.<Void>empty()
                        : Mono.error(noEncontrada()));
    }

    private NewCategory nuevaCategoria(UUID userId, CreateCategoryCommand command) {
        return new NewCategory(
                UuidV7.from(clock.instant()),
                userId,
                command.name().trim(),
                CategoryScope.valueOf(command.appliesTo().trim().toUpperCase()),
                command.icon().trim(),
                command.color().trim().toUpperCase());
    }

    private static Category aplicar(Category guardada, UpdateCategoryCommand parche) {
        return new Category(
                guardada.id(),
                parche.name() == null ? guardada.name() : parche.name().trim(),
                parche.appliesTo() == null
                        ? guardada.appliesTo()
                        : CategoryScope.valueOf(parche.appliesTo().trim().toUpperCase()),
                parche.icon() == null ? guardada.icon() : parche.icon().trim(),
                parche.color() == null ? guardada.color() : parche.color().trim().toUpperCase(),
                guardada.isSystem(),
                guardada.isFallback());
    }

    /**
     * Una categoria de respaldo conserva nombre y tipo (FIN-144). Se compara ya normalizado, asi que repetir el
     * valor guardado no es un cambio, pero cambiar solo las mayusculas del nombre si.
     */
    private static List<DomainError> camposBloqueados(Category guardada, Category resultante) {
        if (!guardada.isFallback()) {
            return List.of();
        }
        List<DomainError> errores = new ArrayList<>();
        if (!resultante.name().equals(guardada.name())) {
            errores.add(DomainError.of(ErrorCodes.INVALID_STATE.getCode(),
                    "Una categoria de respaldo no cambia de nombre", "name"));
        }
        if (resultante.appliesTo() != guardada.appliesTo()) {
            errores.add(DomainError.of(ErrorCodes.INVALID_STATE.getCode(),
                    "Una categoria de respaldo no cambia de tipo", "appliesTo"));
        }
        return errores;
    }

    /**
     * Pasar a EXPENSE o a INCOME no puede dejar movimientos del otro tipo con una categoria que ya no
     * les sirve. Ampliar a BOTH, o no cambiar el alcance, no lo necesita.
     */
    private Mono<Void> alcanceCompatible(Category guardada, CategoryScope nuevo) {
        if (nuevo == guardada.appliesTo() || nuevo == CategoryScope.BOTH) {
            return Mono.empty();
        }
        TransactionType opuesto = nuevo == CategoryScope.EXPENSE ? TransactionType.INCOME : TransactionType.EXPENSE;
        return categorias.hasTransactionsOfType(guardada.id(), opuesto)
                .filter(tiene -> !tiene)
                .switchIfEmpty(Mono.error(() -> new DomainException(ErrorCategory.CONFLICT,
                        ErrorCodes.RESOURCE_IN_USE,
                        "La categoria tiene movimientos de un tipo que el nuevo alcance no admite", "appliesTo")))
                .then();
    }

    /** Inexistente, borrada y ajena dan lo mismo: distinguirlas confirmaria que el id existe. */
    private static DomainException noEncontrada() {
        return new DomainException(ErrorCategory.NOT_FOUND, List.of(
                DomainError.of(ErrorCodes.NOT_FOUND.getCode(), "La categoria no existe", "id")));
    }
}
