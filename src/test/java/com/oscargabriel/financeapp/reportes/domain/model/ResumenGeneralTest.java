package com.oscargabriel.financeapp.reportes.domain.model;

import static com.oscargabriel.financeapp.reportes.support.ResumenMother.BOGOTA;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.DESDE;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.FREELANCE_ID;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.HASTA;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.MERCADO_ID;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.RESTAURANTES_ID;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.SALARIO_ID;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.TRANSPORTE_ID;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.datos;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.datosDelMes;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.gasto;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.gastoEnDolares;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.ingreso;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ResumenGeneralTest {

    private static ResumenGeneral resumen(MovimientoDelResumen... movimientos) {
        return ResumenGeneral.de(DESDE, HASTA, datos(movimientos));
    }

    private static CategoriaDelResumen fila(String nombre, String total, String porcentaje, long cantidad) {
        return new CategoriaDelResumen(nombre, new BigDecimal(total), new BigDecimal(porcentaje), cantidad);
    }

    @Test
    void sumaIngresosYGastosEnLaMonedaBaseYCuentaLosMovimientos() {
        ResumenGeneral resumen = ResumenGeneral.de(DESDE, HASTA, datosDelMes());

        assertThat(resumen.desde()).isEqualTo(DESDE);
        assertThat(resumen.hasta()).isEqualTo(HASTA);
        assertThat(resumen.moneda()).isEqualTo("COP");
        assertThat(resumen.zona()).isEqualTo(BOGOTA);
        assertThat(resumen.ingresos()).isEqualByComparingTo("5300000");
        assertThat(resumen.gastos()).isEqualByComparingTo("1241500.75");
        assertThat(resumen.neto()).isEqualByComparingTo("4058499.25");
        assertThat(resumen.cantidad()).isEqualTo(3);
        assertThat(resumen.vacio()).isFalse();
    }

    @Test
    void laSerieSumaLoMismoQueElEncabezado() {
        ResumenGeneral resumen = ResumenGeneral.de(DESDE, HASTA, datosDelMes());

        assertThat(resumen.serie().agrupacion()).isEqualTo(AgrupacionDelResumen.DIA);
        assertThat(resumen.serie().periodos()).hasSize(31);
        assertThat(resumen.serie().periodos().stream().map(PeriodoDelResumen::ingresos)
                .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo(resumen.ingresos());
        assertThat(resumen.serie().periodos().stream().map(PeriodoDelResumen::gastos)
                .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo(resumen.gastos());
    }

    @Test
    void agrupaCadaTipoEnSuBloqueConPorcentajeYOrdenDeMayorAMenorYPorNombreEnElEmpate() {
        ResumenGeneral resumen = resumen(
                ingreso(FREELANCE_ID, "Freelance", "300000", "2026-10-12T15:00:00Z"),
                ingreso(SALARIO_ID, "Salario", "5000000", "2026-10-05T15:00:00Z"),
                gasto(TRANSPORTE_ID, "Transporte", "100000", "2026-10-06T15:00:00Z"),
                gasto(MERCADO_ID, "Mercado", "1200000", "2026-10-10T15:00:00Z"),
                gasto(RESTAURANTES_ID, "Restaurantes", "100000", "2026-10-08T15:00:00Z"),
                gasto(MERCADO_ID, "Mercado", "300000", "2026-10-20T15:00:00Z"),
                gastoEnDolares("2026-10-21T15:00:00Z"));

        assertThat(resumen.categoriasDeIngreso()).containsExactly(
                fila("Salario", "5000000", "94.3", 1),
                fila("Freelance", "300000", "5.7", 1));
        assertThat(resumen.categoriasDeGasto()).containsExactly(
                fila("Mercado", "1500000", "86.2", 2),
                fila("Restaurantes", "100000", "5.7", 1),
                fila("Transporte", "100000", "5.7", 1),
                fila("Viajes", "41000.0000", "2.4", 1));
    }

    @Test
    void dosCategoriasConElMismoNombreYDistintoIdSonDosFilas() {
        UUID borrada = UUID.fromString("40000000-0000-7000-8000-0000000000aa");

        ResumenGeneral resumen = resumen(
                gasto(MERCADO_ID, "Mercado", "300000", "2026-10-10T15:00:00Z"),
                gasto(borrada, "Mercado", "100000", "2026-10-11T15:00:00Z"));

        assertThat(resumen.categoriasDeGasto()).containsExactly(
                fila("Mercado", "300000", "75.0", 1),
                fila("Mercado", "100000", "25.0", 1));
    }

    @Test
    void unTipoSinMovimientosDejaSuBloqueVacio() {
        ResumenGeneral resumen = resumen(gasto(MERCADO_ID, "Mercado", "620000", "2026-10-10T15:00:00Z"));

        assertThat(resumen.categoriasDeIngreso()).isEmpty();
        assertThat(resumen.categoriasDeGasto()).hasSize(1);
    }

    @Test
    void unRangoSoloConGastosTieneNetoNegativo() {
        ResumenGeneral resumen = resumen(gasto(MERCADO_ID, "Mercado", "620000", "2026-10-10T15:00:00Z"));

        assertThat(resumen.ingresos()).isEqualByComparingTo("0");
        assertThat(resumen.gastos()).isEqualByComparingTo("620000");
        assertThat(resumen.neto()).isEqualByComparingTo("-620000");
    }

    @Test
    void unRangoSinMovimientosEstaVacioConTotalesEnCero() {
        ResumenGeneral resumen = resumen();

        assertThat(resumen.vacio()).isTrue();
        assertThat(resumen.cantidad()).isZero();
        assertThat(resumen.ingresos()).isEqualByComparingTo("0");
        assertThat(resumen.gastos()).isEqualByComparingTo("0");
        assertThat(resumen.neto()).isEqualByComparingTo("0");
        assertThat(resumen.categoriasDeIngreso()).isEmpty();
        assertThat(resumen.categoriasDeGasto()).isEmpty();
        assertThat(resumen.movimientos()).isEmpty();
    }

    @Test
    void elDetalleMezclaIngresosYGastosDelMasRecienteAlMasAntiguo() {
        MovimientoDelResumen dia5 = ingreso(SALARIO_ID, "Salario", "5000000", "2026-10-05T15:00:00Z");
        MovimientoDelResumen dia10 = gasto(MERCADO_ID, "Mercado", "300000", "2026-10-10T15:00:00Z");
        MovimientoDelResumen dia8 = gasto(RESTAURANTES_ID, "Restaurantes", "50000", "2026-10-08T15:00:00Z");

        ResumenGeneral resumen = resumen(dia5, dia10, dia8);

        assertThat(resumen.movimientos()).containsExactly(dia10, dia8, dia5);
    }
}
