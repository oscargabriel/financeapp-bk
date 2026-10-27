package com.oscargabriel.financeapp.core.application.usecase;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import com.oscargabriel.financeapp.compartido.domain.exceptions.BadRequestException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.exceptions.responses.ErrorDetail;
import com.oscargabriel.financeapp.core.domain.model.Plan;
import com.oscargabriel.financeapp.core.domain.port.in.ResolvePlanPort;

import reactor.core.publisher.Mono;

/**
 * Lo compartido es del acceso total (FIN-170). Que plan lo da lo dice {@link Plan#daAccesoTotal()}; esto solo
 * traduce la falta de acceso en el 403 de siempre, para no repetir el mensaje y el field en cada caso de uso.
 */
final class AccesoTotal {

    private AccesoTotal() {
    }

    /** Vacio con acceso total; sin el falla con el 403 sobre {@code plan}. */
    static Mono<Void> exigir(ResolvePlanPort planes, UUID userId) {
        return planes.effective(userId)
                .filter(plan -> !plan.daAccesoTotal())
                .flatMap(plan -> Mono.<Void>error(rechazo("plan")));
    }

    /** El rechazo para quien lo lanza sin Mono, con el field que corresponda (plan, o ids[i] en un lote). */
    static BadRequestException rechazo(String field) {
        return new BadRequestException(HttpStatus.FORBIDDEN, List.of(detalle(field)));
    }

    /** El error de un solo field, para el lote que reporta varios (un 403 con un error por id, o un fallido). */
    static ErrorDetail detalle(String field) {
        return ErrorDetail.of(ErrorCodes.FULL_ACCESS_REQUIRED.getCode(), "Requiere acceso total", field);
    }
}
