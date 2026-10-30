package com.oscargabriel.financeapp.reportes.application.usecase;

import static com.oscargabriel.financeapp.reportes.support.ResumenMother.DESDE;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.HASTA;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.datos;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.datosDelMes;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.support.TextosReales;
import com.oscargabriel.financeapp.reportes.domain.model.ResumenGeneral;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDeCategoria;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDelDetalle;

class TextosDelResumenTest {

    private final TextosDelResumen es = new TextosDelResumen(TextosReales.puerto(), Locale.of("es"));
    private final TextosDelResumen en = new TextosDelResumen(TextosReales.puerto(), Locale.of("en"));

    private static ResumenGeneral delMes() {
        return ResumenGeneral.de(DESDE, HASTA, datosDelMes());
    }

    private static ResumenGeneral vacio() {
        return ResumenGeneral.de(DESDE, HASTA, datos());
    }

    @Test
    void laVistaEnEspanolTraeRotulosMontosFechasYPorcentajesDeEsCo() {
        VistaDelResumen vista = es.vista(delMes());

        assertThat(vista).isEqualTo(new VistaDelResumen(
                "Resumen general",
                "Período", "1 de octubre de 2026 – 31 de octubre de 2026",
                "Moneda", "COP",
                "Ingresos", "5.300.000 COP",
                "Gastos", "1.241.500,75 COP",
                "Neto", "4.058.499,25 COP",
                "Movimientos", "3",
                "", false,
                "Ingresos por categoría", "No hay ingresos en el rango",
                "Gastos por categoría", "No hay gastos en el rango",
                new FilaDeCategoria("Categoría", "Total", "%", "Movimientos"),
                List.of(new FilaDeCategoria("Salario", "5.300.000 COP", "100,0%", "1")),
                List.of(new FilaDeCategoria("Mercado", "1.200.500,75 COP", "96,7%", "1"),
                        new FilaDeCategoria("Viajes", "41.000 COP", "3,3%", "1")),
                "Detalle",
                new FilaDelDetalle("Fecha", "Tipo", "Descripción", "Categoría", "Cuenta", "Monto",
                        "Monto en la cuenta"),
                List.of(new FilaDelDetalle("20/10/2026", "Gasto", "Gasto", "Viajes", "Billetera USD", "41.000 COP",
                                "10 USD"),
                        new FilaDelDetalle("15/10/2026", "Gasto", "Gasto", "Mercado", "Efectivo", "1.200.500,75 COP", ""),
                        new FilaDelDetalle("05/10/2026", "Ingreso", "Ingreso", "Salario", "Efectivo", "5.300.000 COP",
                                ""))));
    }

    @Test
    void laVistaEnInglesTraeRotulosMontosFechasYPorcentajesDeEnUs() {
        VistaDelResumen vista = en.vista(delMes());

        assertThat(vista).isEqualTo(new VistaDelResumen(
                "General summary",
                "Period", "October 1, 2026 – October 31, 2026",
                "Currency", "COP",
                "Income", "5,300,000 COP",
                "Expenses", "1,241,500.75 COP",
                "Net", "4,058,499.25 COP",
                "Transactions", "3",
                "", false,
                "Income by category", "No income in this period",
                "Expenses by category", "No expenses in this period",
                new FilaDeCategoria("Category", "Total", "%", "Transactions"),
                List.of(new FilaDeCategoria("Salario", "5,300,000 COP", "100.0%", "1")),
                List.of(new FilaDeCategoria("Mercado", "1,200,500.75 COP", "96.7%", "1"),
                        new FilaDeCategoria("Viajes", "41,000 COP", "3.3%", "1")),
                "Details",
                new FilaDelDetalle("Date", "Type", "Description", "Category", "Account", "Amount", "Account amount"),
                List.of(new FilaDelDetalle("10/20/2026", "Expense", "Gasto", "Viajes", "Billetera USD", "41,000 COP",
                                "10 USD"),
                        new FilaDelDetalle("10/15/2026", "Expense", "Gasto", "Mercado", "Efectivo", "1,200,500.75 COP",
                                ""),
                        new FilaDelDetalle("10/05/2026", "Income", "Ingreso", "Salario", "Efectivo", "5,300,000 COP",
                                ""))));
    }

    @Test
    void laFechaDelDetalleEsLaDelDiaEnLaZonaDelUsuarioAunqueEnUtcSeaLaDelDiaSiguiente() {
        assertThat(es.vista(delMes()).detalle()).extracting(FilaDelDetalle::fecha)
                .contains("15/10/2026").doesNotContain("16/10/2026");
        assertThat(en.vista(delMes()).detalle()).extracting(FilaDelDetalle::fecha)
                .contains("10/15/2026").doesNotContain("10/16/2026");
    }

    @Test
    void unRangoVacioTraeElAvisoYTotalesEnCeroSinFilas() {
        VistaDelResumen enEspanol = es.vista(vacio());
        VistaDelResumen enIngles = en.vista(vacio());

        assertThat(enEspanol.vacio()).isTrue();
        assertThat(enEspanol.aviso()).isEqualTo("No hay ingresos ni gastos en el rango seleccionado.");
        assertThat(enEspanol.ingresos()).isEqualTo("0 COP");
        assertThat(enEspanol.neto()).isEqualTo("0 COP");
        assertThat(enEspanol.movimientos()).isEqualTo("0");
        assertThat(enEspanol.categoriasDeIngreso()).isEmpty();
        assertThat(enEspanol.categoriasDeGasto()).isEmpty();
        assertThat(enEspanol.detalle()).isEmpty();
        assertThat(enIngles.aviso()).isEqualTo("There is no income or expenses in the selected range.");
    }

    @Test
    void elNombreDelArchivoLlevaLasFechasIsoYElIdiomaDelUsuario() {
        assertThat(es.archivo(DESDE, HASTA)).isEqualTo("resumen-2026-10-01-2026-10-31.pdf");
        assertThat(en.archivo(DESDE, HASTA)).isEqualTo("summary-2026-10-01-2026-10-31.pdf");
    }
}
