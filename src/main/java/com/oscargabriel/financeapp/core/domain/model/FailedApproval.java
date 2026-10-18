package com.oscargabriel.financeapp.core.domain.model;

import java.util.List;
import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.exceptions.responses.ErrorDetail;

/** Un id del lote que no se aprobo y por que (FIN-139): los mismos errores, con el mismo field, que aprobarlo de a uno. */
public record FailedApproval(UUID id, List<ErrorDetail> errors) {
}
