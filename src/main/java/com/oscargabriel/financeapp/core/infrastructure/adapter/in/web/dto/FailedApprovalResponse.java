package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.util.List;
import java.util.Locale;

import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.dto.ErrorDetail;
import com.oscargabriel.financeapp.core.domain.model.FailedApproval;

/**
 * Un id del lote que no se aprobo (FIN-139). El field de cada error es el del movimiento, sin ids[i] delante.
 * Es un 200: sus errores no pasan por WebExceptionHandler, asi que se traducen aqui.
 */
public record FailedApprovalResponse(String id, List<ErrorDetail> errors) {

    public static FailedApprovalResponse from(FailedApproval fallido, TextoTraducidoPort texto, Locale idioma) {
        return new FailedApprovalResponse(fallido.id().toString(),
                fallido.errors().stream().map(error -> ErrorDetail.from(error, texto, idioma)).toList());
    }
}
