package com.oscargabriel.financeapp.reportes.domain.model;

import static com.oscargabriel.financeapp.reportes.support.ResumenMother.BOGOTA;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.MERCADO_ID;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.SALARIO_ID;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.gasto;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.gastoEnDolares;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.ingreso;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class SerieDelResumenTest {

    private static LocalDate dia(String fecha) {
        return LocalDate.parse(fecha);
    }

    private static SerieDelResumen serie(String desde, String hasta, MovimientoDelResumen... movimientos) {
        return SerieDelResumen.de(dia(desde), dia(hasta), BOGOTA, List.of(movimientos));
    }

    private static void assertPeriodo(PeriodoDelResumen periodo, String inicio, String fin) {
        assertThat(periodo.inicio()).isEqualTo(dia(inicio));
        assertThat(periodo.fin()).isEqualTo(dia(fin));
    }

    @Test
    void unRangoDe62DiasTieneUnPuntoPorDia() {
        SerieDelResumen serie = serie("2026-10-01", "2026-12-01");

        assertThat(serie.agrupacion()).isEqualTo(AgrupacionDelResumen.DIA);
        assertThat(serie.periodos()).hasSize(62);
        assertPeriodo(serie.periodos().getFirst(), "2026-10-01", "2026-10-01");
        assertPeriodo(serie.periodos().getLast(), "2026-12-01", "2026-12-01");
    }

    @Test
    void unRangoDe63DiasPasaASemanas() {
        SerieDelResumen serie = serie("2026-10-01", "2026-12-02");

        assertThat(serie.agrupacion()).isEqualTo(AgrupacionDelResumen.SEMANA);
    }

    @Test
    void lasSemanasVanDeLunesADomingoConLosBordesRecortados() {
        SerieDelResumen serie = serie("2026-10-01", "2026-12-31");

        assertThat(serie.agrupacion()).isEqualTo(AgrupacionDelResumen.SEMANA);
        assertThat(serie.periodos()).hasSize(14);
        assertPeriodo(serie.periodos().get(0), "2026-10-01", "2026-10-04");
        assertPeriodo(serie.periodos().get(1), "2026-10-05", "2026-10-11");
        assertPeriodo(serie.periodos().get(13), "2026-12-28", "2026-12-31");
    }

    @Test
    void unAnioExactoSigueEnSemanas() {
        assertThat(serie("2026-01-01", "2026-12-31").agrupacion()).isEqualTo(AgrupacionDelResumen.SEMANA);
        assertThat(serie("2024-01-01", "2024-12-31").agrupacion()).isEqualTo(AgrupacionDelResumen.SEMANA);
    }

    @Test
    void unAnioYUnDiaPasaAMesesYElUltimoSumaUnSoloDia() {
        SerieDelResumen serie = serie("2026-01-01", "2027-01-01");

        assertThat(serie.agrupacion()).isEqualTo(AgrupacionDelResumen.MES);
        assertThat(serie.periodos()).hasSize(13);
        assertPeriodo(serie.periodos().getFirst(), "2026-01-01", "2026-01-31");
        assertPeriodo(serie.periodos().getLast(), "2027-01-01", "2027-01-01");
    }

    @Test
    void losMesesDeLosBordesSeRecortan() {
        SerieDelResumen serie = serie("2026-01-15", "2027-03-10");

        assertThat(serie.agrupacion()).isEqualTo(AgrupacionDelResumen.MES);
        assertThat(serie.periodos()).hasSize(15);
        assertPeriodo(serie.periodos().getFirst(), "2026-01-15", "2026-01-31");
        assertPeriodo(serie.periodos().getLast(), "2027-03-01", "2027-03-10");
    }

    @Test
    void unDiaSinMovimientosVaEnCero() {
        SerieDelResumen serie = serie("2026-10-01", "2026-10-31",
                ingreso(SALARIO_ID, "Salario", "5000000", "2026-10-05T17:00:00Z"));

        PeriodoDelResumen dia10 = serie.periodos().get(9);
        assertPeriodo(dia10, "2026-10-10", "2026-10-10");
        assertThat(dia10.ingresos()).isEqualByComparingTo("0");
        assertThat(dia10.gastos()).isEqualByComparingTo("0");
    }

    @Test
    void unRangoDeUnDiaTieneUnPeriodo() {
        SerieDelResumen serie = serie("2026-10-05", "2026-10-05",
                gasto(MERCADO_ID, "Mercado", "300000", "2026-10-05T17:00:00Z"));

        assertThat(serie.agrupacion()).isEqualTo(AgrupacionDelResumen.DIA);
        assertThat(serie.periodos()).hasSize(1);
        assertThat(serie.periodos().getFirst().gastos()).isEqualByComparingTo("300000");
    }

    @Test
    void elGastoDeLaNocheSumaEnElDiaDeLaZonaDelUsuario() {
        SerieDelResumen serie = serie("2026-10-01", "2026-10-31",
                gasto(MERCADO_ID, "Mercado", "1200500.75", "2026-10-06T04:30:00Z"));

        assertThat(serie.periodos().get(4).gastos()).isEqualByComparingTo("1200500.75");
        assertThat(serie.periodos().get(5).gastos()).isEqualByComparingTo("0");
    }

    @Test
    void ingresosYGastosVanEnSeriesSeparadasConSuMontoBase() {
        SerieDelResumen serie = serie("2026-10-01", "2026-10-31",
                ingreso(SALARIO_ID, "Salario", "5000000", "2026-10-05T17:00:00Z"),
                gasto(MERCADO_ID, "Mercado", "300000", "2026-10-05T18:00:00Z"),
                gastoEnDolares("2026-10-05T19:00:00Z"));

        PeriodoDelResumen dia5 = serie.periodos().get(4);
        assertThat(dia5.ingresos()).isEqualByComparingTo("5000000");
        assertThat(dia5.gastos()).isEqualByComparingTo("341000");
    }

    @Test
    void sinMovimientosTodosLosPeriodosVanEnCero() {
        SerieDelResumen serie = serie("2026-10-01", "2026-10-31");

        assertThat(serie.periodos()).hasSize(31).allSatisfy(p -> {
            assertThat(p.ingresos()).isEqualByComparingTo("0");
            assertThat(p.gastos()).isEqualByComparingTo("0");
        });
    }

    @Test
    void unMovimientoFueraDelRangoSeIgnora() {
        SerieDelResumen serie = serie("2026-10-01", "2026-10-31",
                gasto(MERCADO_ID, "Mercado", "300000", "2026-11-05T17:00:00Z"));

        assertThat(serie.periodos()).allSatisfy(p -> assertThat(p.gastos()).isEqualByComparingTo("0"));
    }

    @Test
    void unRangoDeMilesDeAniosConMilesDeMovimientosSeReparteEnUnaSolaPasada() {
        LocalDate desde = dia("2000-01-01");
        LocalDate hasta = dia("9999-12-31");
        long dias = hasta.toEpochDay() - desde.toEpochDay();
        List<MovimientoDelResumen> movimientos = new ArrayList<>();
        BigDecimal ingresos = BigDecimal.ZERO;
        BigDecimal gastos = BigDecimal.ZERO;
        for (int i = 0; i < 4000; i++) {
            LocalDate fecha = LocalDate.ofEpochDay(desde.toEpochDay() + dias * i / 3999);
            String instante = fecha.atTime(12, 0).atZone(BOGOTA).toInstant().toString();
            if (i % 2 == 0) {
                movimientos.add(ingreso(SALARIO_ID, "Salario", "1000", instante));
                ingresos = ingresos.add(new BigDecimal("1000"));
            } else {
                movimientos.add(gasto(MERCADO_ID, "Mercado", "250", instante));
                gastos = gastos.add(new BigDecimal("250"));
            }
        }

        SerieDelResumen serie = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> SerieDelResumen.de(desde, hasta, BOGOTA, movimientos));

        assertThat(serie.agrupacion()).isEqualTo(AgrupacionDelResumen.MES);
        assertThat(serie.periodos()).hasSize(8000 * 12);
        assertThat(serie.periodos().stream().map(PeriodoDelResumen::ingresos).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(ingresos);
        assertThat(serie.periodos().stream().map(PeriodoDelResumen::gastos).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(gastos);
    }
}
