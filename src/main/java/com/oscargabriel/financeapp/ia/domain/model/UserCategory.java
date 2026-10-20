package com.oscargabriel.financeapp.ia.domain.model;

import java.util.UUID;

/**
 * Una categoria viva del usuario, con el tipo de movimiento para el que sirve. fallback marca «Otros gastos» y «Otros
 * ingresos» (FIN-144), donde queda lo que el asistente no clasifica (FIN-145).
 */
public record UserCategory(UUID id, String name, CategoryScope appliesTo, boolean fallback) {
}
