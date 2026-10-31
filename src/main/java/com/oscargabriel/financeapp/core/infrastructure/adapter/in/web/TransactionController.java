package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web;

import java.time.Clock;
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

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.UsuarioDelToken;
import com.oscargabriel.financeapp.core.domain.model.TransactionOrigin;
import com.oscargabriel.financeapp.core.domain.model.TransactionStatus;
import com.oscargabriel.financeapp.core.domain.port.in.DescribeSharingPort;
import com.oscargabriel.financeapp.core.domain.port.in.TransactionPort;
import com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto.CreateTransactionRequest;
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
                .as(movimientos -> TransactionResponseAssembler.responder(compartido, clock, jwt, movimientos));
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
                .flatMap(t -> TransactionResponseAssembler.responder(compartido, clock, jwt, t));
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
                .as(movimientos -> TransactionResponseAssembler.responder(compartido, clock, jwt, movimientos))
                .flatMapIterable(respuestas -> respuestas);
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

    private static UUID uuid(String valor, String descripcion, String campo) {
        try {
            return UUID.fromString(valor);
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCategory.INVALID_INPUT, ErrorCodes.VALIDATION_ERROR, descripcion, campo, e);
        }
    }
}
