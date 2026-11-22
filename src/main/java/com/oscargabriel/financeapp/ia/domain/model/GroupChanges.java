package com.oscargabriel.financeapp.ia.domain.model;

import java.util.List;
import java.util.UUID;

/**
 * Lo que un mensaje hace sobre el ultimo registro (FIN-270), ya resuelto a ids y en el orden del registro: las
 * correcciones, los pendientes a descartar y los pendientes a confirmar. Se aplican en ese orden y en una sola
 * transaccion. Las listas nunca son null.
 */
public record GroupChanges(List<PendingCorrection> correcciones, List<UUID> descartar, List<UUID> confirmar) {
}
