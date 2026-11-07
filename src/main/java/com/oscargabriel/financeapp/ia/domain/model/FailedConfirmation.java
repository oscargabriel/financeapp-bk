package com.oscargabriel.financeapp.ia.domain.model;

import java.util.List;
import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;

/** Un pendiente que no se confirmo (FIN-270) y los errores del core: sigue pendiente, sin mover saldos. */
public record FailedConfirmation(UUID transactionId, List<DomainError> errors) {
}
