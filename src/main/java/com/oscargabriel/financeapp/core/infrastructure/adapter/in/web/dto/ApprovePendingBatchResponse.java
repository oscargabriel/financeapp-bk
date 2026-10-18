package com.oscargabriel.financeapp.core.infrastructure.adapter.in.web.dto;

import java.util.List;

/** La aprobacion en lote (FIN-139): los aprobados y los que no, los dos en el orden de la peticion. */
public record ApprovePendingBatchResponse(List<TransactionResponse> approved, List<FailedApprovalResponse> failed) {
}
