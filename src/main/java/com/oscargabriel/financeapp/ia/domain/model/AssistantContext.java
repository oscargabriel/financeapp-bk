package com.oscargabriel.financeapp.ia.domain.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Lo que el modelo sabe del usuario para elegir: nombres, nunca ids ni saldos (design.md de FA-77, decision 3).
 * tarjetas son las cuentas que son tarjeta de credito, para que ponga las cuotas solo en sus gastos (FIN-267).
 * pendiente es la aclaracion que espera respuesta en ese canal, o null (FIN-136). grupo son los movimientos del
 * ultimo registro que siguen sin confirmar, numerados, o vacio (FIN-269).
 */
public record AssistantContext(LocalDate hoy, List<String> cuentas, List<String> tarjetas,
        List<CategoriaConAmbito> categorias, AssistantConversation pendiente, List<PendienteDelGrupo> grupo) {

    public AssistantContext {
        cuentas = List.copyOf(cuentas);
        tarjetas = List.copyOf(tarjetas);
        categorias = List.copyOf(categorias);
        grupo = List.copyOf(grupo);
    }

    public record CategoriaConAmbito(String nombre, CategoryScope ambito) {
    }

    /** Un movimiento del ultimo registro tal como lo ve el modelo: por su numero, sin id (FIN-269). */
    public record PendienteDelGrupo(int numero, String tipo, String monto, String moneda, String cuenta,
            String cuentaDestino, String categoria, String descripcion, LocalDate fecha, Integer cuotas) {
    }
}
