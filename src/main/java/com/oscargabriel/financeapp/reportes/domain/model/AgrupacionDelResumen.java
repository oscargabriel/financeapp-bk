package com.oscargabriel.financeapp.reportes.domain.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

/**
 * Cada cuanto tiene un punto la grafica del resumen (FIN-210, design.md, decision 1): por dia hasta 62 dias, por semana
 * de lunes a domingo hasta un ano (el dia anterior al mismo dia del ano siguiente) y por mes calendario despues.
 */
public enum AgrupacionDelResumen {
    DIA,
    SEMANA,
    MES;

    private static final long MAX_DIAS_POR_DIA = 62;

    public static AgrupacionDelResumen para(LocalDate desde, LocalDate hasta) {
        if (ChronoUnit.DAYS.between(desde, hasta) + 1 <= MAX_DIAS_POR_DIA) {
            return DIA;
        }
        return hasta.isAfter(desde.plusYears(1).minusDays(1)) ? MES : SEMANA;
    }

    /** El ultimo dia del periodo natural (sin recortar al rango) que contiene a {@code dia}. */
    LocalDate finDelPeriodo(LocalDate dia) {
        return switch (this) {
            case DIA -> dia;
            case SEMANA -> dia.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
            case MES -> dia.with(TemporalAdjusters.lastDayOfMonth());
        };
    }
}
