package com.oscargabriel.financeapp.ia.domain.model;

import java.time.LocalDate;
import java.util.List;

/**
 * Lo que el modelo sabe del usuario para elegir: nombres, nunca ids ni saldos (design.md de FA-77,
 * decision 3). tarjetas son las cuentas que son tarjeta de credito, para que ponga las cuotas solo en sus gastos
 * (FIN-267). pendiente es la aclaracion que espera respuesta en ese canal, o null (FIN-136).
 */
public record AssistantContext(LocalDate hoy, List<String> cuentas, List<String> tarjetas,
        List<CategoriaConAmbito> categorias, AssistantConversation pendiente) {

    public AssistantContext {
        cuentas = List.copyOf(cuentas);
        tarjetas = List.copyOf(tarjetas);
        categorias = List.copyOf(categorias);
    }

    public record CategoriaConAmbito(String nombre, CategoryScope ambito) {
    }
}
