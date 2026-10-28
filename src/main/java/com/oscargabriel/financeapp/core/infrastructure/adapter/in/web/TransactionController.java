package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoDeErrorPort;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.UsuarioDelToken;
import com.oscargabriel.financeapp.core.domain.model.Sharing;
import com.oscargabriel.financeapp.core.domain.model.Transaction;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.port.in.DescribeSharingPort;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionPort;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.ApprovePendingBatchResponse;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.ApprovePendingRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.CreateTransactionRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.FailedApprovalResponse;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.PendingBatchRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.TransactionResponse;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.UpdateTransactionRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.validation.Formatos;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/transactions")
@AllArgsConstructor
public class TransactionController {

    /**
     * El tope de FA-26: varios meses de extracto y, con elementos tipicos, bien por debajo del MB
     * del codec.
     */
    static final int TOPE_LOTE = 500;

    private static final Pattern CORREO = Pattern.compile(Formatos.EMAIL);

    private final TransactionPort movimientos;
    private final DescribeSharingPort compartido;
    private final Clock clock;
    private final TextoDeErrorPort textos;

    /**
     * Mono de la lista y no Flux: transmitir el Flux mandaria el 201 y los primeros elementos antes de
     * que falle un INSERT posterior, y el cliente creeria que entraron aunque la base haga rollback.
     *
     * Las constraints del parametro activan la validacion de metodo de Spring: el tamano del lote, los
     * elementos nulos y las reglas de cada record salen juntos, cada uno con su indice.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<List<TransactionResponse>> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody
            @Size(min = 1, max = TOPE_LOTE, message = "error.validacion.lote-movimientos-tamano")
            List<@NotNull(message = "error.validacion.elemento-nulo") @Valid CreateTransactionRequest> lote) {
        return Flux.defer(() -> movimientos.create(UsuarioDelToken.de(jwt), TransactionOrigin.WEB,
                        TransactionStatus.CONFIRMED, lote.stream().map(CreateTransactionRequest::toCommand).toList()))
                .as(movimientos -> responder(jwt, movimientos));
    }

    @PatchMapping("/{id}")
    public Mono<TransactionResponse> update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String id,
            @Valid @RequestBody UpdateTransactionRequest parche) {
        return Mono.defer(() -> {
                    UUID movimiento = parseId(id);
                    if (parche.sinCambios()) {
                        throw new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR,
                                "error.validacion.parche-vacio", "body");
                    }
                    return movimientos.update(UsuarioDelToken.de(jwt), movimiento, parche.toCommand());
                })
                .flatMap(t -> responder(jwt, t));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return Mono.defer(() -> movimientos.delete(UsuarioDelToken.de(jwt), parseId(id)));
    }

    /**
     * No choca con /{id}: no hay GET sobre un movimiento. sharedBy filtra por quien compartio (FIN-68); su formato se
     * valida aqui, como el de los demas query params, y el caso de uso lo normaliza.
     */
    @GetMapping("/pending")
    public Flux<TransactionResponse> pending(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String sharedBy) {
        return Flux.defer(() -> movimientos.pending(UsuarioDelToken.de(jwt), parseSharedBy(sharedBy)))
                .as(movimientos -> responder(jwt, movimientos))
                .flatMapIterable(respuestas -> respuestas);
    }

    @PostMapping("/{id}/approve")
    public Mono<TransactionResponse> approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
            @RequestBody(required = false) ApprovePendingRequest cuerpo) {
        return Mono.defer(() -> movimientos.approve(UsuarioDelToken.de(jwt), parseId(id),
                        ApprovePendingRequest.toChoice(cuerpo)))
                .flatMap(t -> responder(jwt, t));
    }

    /**
     * Varios pendientes, de cualquier grupo (FIN-139). No es todo o nada: 200 aunque no se apruebe ninguno, con los
     * errores de cada id dentro del cuerpo. No choca con /{id}/approve: Spring prefiere el segmento literal.
     */
    @PostMapping("/pending/approve")
    public Mono<ApprovePendingBatchResponse> approveBatch(@AuthenticationPrincipal Jwt jwt, ServerWebExchange exchange,
            @Valid @RequestBody PendingBatchRequest lote) {
        return Mono.defer(() -> movimientos.approveBatch(UsuarioDelToken.de(jwt), lote.toIds()))
                .flatMap(resultado -> responder(jwt, Flux.fromIterable(resultado.approved()))
                        .map(aprobados -> new ApprovePendingBatchResponse(aprobados,
                                resultado.failed().stream()
                                        .map(fallido -> FailedApprovalResponse.from(fallido, textos,
                                                exchange.getLocaleContext().getLocale()))
                                        .toList())));
    }

    /**
     * Varios pendientes, de cualquier grupo, todos o ninguno (FIN-68). No choca con /{id}/reject: Spring prefiere el
     * segmento literal.
     */
    @PostMapping("/pending/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> rejectBatch(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PendingBatchRequest lote) {
        return Mono.defer(() -> movimientos.rejectBatch(UsuarioDelToken.de(jwt), lote.toIds()));
    }

    /** Solo un pendiente: sobre un confirmado es 409, para no borrarlo creyendo rechazar. */
    @PostMapping("/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> reject(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return Mono.defer(() -> movimientos.reject(UsuarioDelToken.de(jwt), parseId(id)));
    }

    /**
     * Confirma todo lo que sigue pendiente del grupo, o nada (FIN-58). Mono de la lista, como el alta: el 200 sale
     * solo si se confirmaron todos.
     */
    @PostMapping("/groups/{groupId}/approve")
    public Mono<List<TransactionResponse>> approveGroup(@AuthenticationPrincipal Jwt jwt, @PathVariable String groupId) {
        return Flux.defer(() -> movimientos.approveGroup(UsuarioDelToken.de(jwt), parseGroupId(groupId)))
                .as(movimientos -> responder(jwt, movimientos));
    }

    @PostMapping("/groups/{groupId}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> rejectGroup(@AuthenticationPrincipal Jwt jwt, @PathVariable String groupId) {
        return Mono.defer(() -> movimientos.rejectGroup(UsuarioDelToken.de(jwt), parseGroupId(groupId)));
    }

    /**
     * Cada movimiento con lo compartido (FIN-66), leido con una sola consulta para toda la lista. Mono de la lista:
     * el alta y la confirmacion de grupo responden solo si se guardo todo.
     */
    private Mono<List<TransactionResponse>> responder(Jwt jwt, Flux<Transaction> movimientos) {
        return movimientos.collectList()
                .flatMap(lista -> compartido.describe(UsuarioDelToken.de(jwt), lista.stream().map(Transaction::id).toList())
                        .map(porId -> {
                            Instant ahora = clock.instant();
                            return lista.stream()
                                    .map(t -> TransactionResponse.from(t, ahora, porId.getOrDefault(t.id(), Sharing.NONE)))
                                    .toList();
                        }));
    }

    private Mono<TransactionResponse> responder(Jwt jwt, Transaction movimiento) {
        return responder(jwt, Flux.just(movimiento)).map(List::getFirst);
    }

    /** A mano y no como UUID de Spring: su conversion fallida saldria como JSON_PARSING_ERROR del cuerpo. */
    private static UUID parseId(String valor) {
        return uuid(valor, "error.validacion.id-movimiento-uuid", "id");
    }

    private static Optional<String> parseSharedBy(String valor) {
        if (valor == null) {
            return Optional.empty();
        }
        if (valor.isBlank() || valor.length() > 255 || !CORREO.matcher(valor).matches()) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR,
                    "error.validacion.filtro-correo", "sharedBy");
        }
        return Optional.of(valor);
    }

    private static UUID parseGroupId(String valor) {
        return uuid(valor, "error.validacion.id-grupo-uuid", "groupId");
    }

    private static UUID uuid(String valor, String descripcion, String campo) {
        try {
            return UUID.fromString(valor);
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, descripcion, campo, e);
        }
    }
}
