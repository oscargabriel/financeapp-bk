package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.UsuarioDelToken;
import com.oscargabriel.financeapp.core.domain.port.in.DescribeSharingPort;
import com.oscargabriel.financeapp.core.domain.port.in.PendingApprovalPort;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.ApprovePendingBatchResponse;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.ApprovePendingRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.FailedApprovalResponse;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.PendingBatchRequest;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.TransactionResponse;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/transactions")
@AllArgsConstructor
public class PendingApprovalController {

    private final PendingApprovalPort aprobacion;
    private final DescribeSharingPort compartido;
    private final Clock clock;
    private final TextoTraducidoPort textos;

    @PostMapping("/{id}/approve")
    public Mono<TransactionResponse> approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
            @RequestBody(required = false) ApprovePendingRequest cuerpo) {
        return Mono.defer(() -> aprobacion.approve(UsuarioDelToken.de(jwt), parseId(id),
                        ApprovePendingRequest.toChoice(cuerpo)))
                .flatMap(t -> TransactionResponseAssembler.responder(compartido, clock, jwt, t));
    }

    /**
     * Varios pendientes, de cualquier grupo (FIN-139). No es todo o nada: 200 aunque no se apruebe ninguno, con los
     * errores de cada id dentro del cuerpo. No choca con /{id}/approve: Spring prefiere el segmento literal.
     */
    @PostMapping("/pending/approve")
    public Mono<ApprovePendingBatchResponse> approveBatch(@AuthenticationPrincipal Jwt jwt, ServerWebExchange exchange,
            @Valid @RequestBody PendingBatchRequest lote) {
        return Mono.defer(() -> aprobacion.approveBatch(UsuarioDelToken.de(jwt), lote.toIds()))
                .flatMap(resultado -> TransactionResponseAssembler.responder(compartido, clock, jwt,
                                Flux.fromIterable(resultado.approved()))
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
        return Mono.defer(() -> aprobacion.rejectBatch(UsuarioDelToken.de(jwt), lote.toIds()));
    }

    /** Solo un pendiente: sobre un confirmado es 409, para no borrarlo creyendo rechazar. */
    @PostMapping("/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> reject(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return Mono.defer(() -> aprobacion.reject(UsuarioDelToken.de(jwt), parseId(id)));
    }

    /**
     * Confirma todo lo que sigue pendiente del grupo, o nada (FIN-58). Mono de la lista, como el alta: el 200 sale
     * solo si se confirmaron todos.
     */
    @PostMapping("/groups/{groupId}/approve")
    public Mono<List<TransactionResponse>> approveGroup(@AuthenticationPrincipal Jwt jwt, @PathVariable String groupId) {
        return Flux.defer(() -> aprobacion.approveGroup(UsuarioDelToken.de(jwt), parseGroupId(groupId)))
                .as(movimientos -> TransactionResponseAssembler.responder(compartido, clock, jwt, movimientos));
    }

    @PostMapping("/groups/{groupId}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> rejectGroup(@AuthenticationPrincipal Jwt jwt, @PathVariable String groupId) {
        return Mono.defer(() -> aprobacion.rejectGroup(UsuarioDelToken.de(jwt), parseGroupId(groupId)));
    }

    /** A mano y no como UUID de Spring: su conversion fallida saldria como JSON_PARSING_ERROR del cuerpo. */
    private static UUID parseId(String valor) {
        return uuid(valor, "error.validacion.id-movimiento-uuid", "id");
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
