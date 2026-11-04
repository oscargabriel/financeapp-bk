package com.oscargabriel.financeapp.reportes.application.usecase;

import static com.oscargabriel.financeapp.reportes.support.ResumenMother.DESDE;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.HASTA;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.datos;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.datosDelMes;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.MERCADO_ID;
import static com.oscargabriel.financeapp.reportes.support.ResumenMother.gasto;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.support.TextosReales;
import com.oscargabriel.financeapp.reportes.domain.model.ResumenGeneral;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDeCategoria;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDelDetalle;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.Grafica;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.PuntoDeLaGrafica;

class TextosDelResumenTest {

    private final TextosDelResumen es = textos("es", DateFormat.DMY, NumberFormat.DOT_COMMA);
    private final TextosDelResumen en = textos("en", DateFormat.MDY, NumberFormat.COMMA_DOT);

    private static TextosDelResumen textos(String idioma, DateFormat fechas, NumberFormat numeros) {
        return new TextosDelResumen(TextosReales.puerto(), Locale.of(idioma), fechas, numeros);
    }

    private static List<String> fechasDelDetalle(VistaDelResumen vista) {
        return vista.detalle().stream().map(FilaDelDetalle::fecha).toList();
    }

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
                "Período", "01/10/2026 – 31/10/2026",
                "Moneda", "COP",
                "Ingresos", "5.300.000 COP",
                "Gastos", "1.241.500,75 COP",
                "Neto", "4.058.499,25 COP", false,
                "Movimientos", "3",
                "", false, vista.grafica(),
                "Ingresos por categoría", "No hay ingresos en el rango",
                "Gastos por categoría", "No hay gastos en el rango",
                new FilaDeCategoria("Categoría", "Total", "%", "Movimientos"),
                List.of(new FilaDeCategoria("Salario", "5.300.000 COP", "100,0%", "1")),
                List.of(new FilaDeCategoria("Mercado", "1.200.500,75 COP", "96,7%", "1"),
                        new FilaDeCategoria("Viajes", "41.000 COP", "3,3%", "1")),
                "Detalle",
                new FilaDelDetalle("Fecha", "Tipo", "Descripción", "Categoría", "Cuenta", "Monto",
                        "Monto en la cuenta", false),
                List.of(new FilaDelDetalle("20/10/2026", "Gasto", "Gasto", "Viajes", "Billetera USD", "41.000 COP",
                                "10 USD", false),
                        new FilaDelDetalle("15/10/2026", "Gasto", "Gasto", "Mercado", "Efectivo", "1.200.500,75 COP", "",
                                false),
                        new FilaDelDetalle("05/10/2026", "Ingreso", "Ingreso", "Salario", "Efectivo", "5.300.000 COP",
                                "", true)),
                "Página {0} de {1}"));
    }

    @Test
    void laVistaEnInglesTraeRotulosMontosFechasYPorcentajesDeEnUs() {
        VistaDelResumen vista = en.vista(delMes());

        assertThat(vista).isEqualTo(new VistaDelResumen(
                "General summary",
                "Period", "10/01/2026 – 10/31/2026",
                "Currency", "COP",
                "Income", "5,300,000 COP",
                "Expenses", "1,241,500.75 COP",
                "Net", "4,058,499.25 COP", false,
                "Transactions", "3",
                "", false, vista.grafica(),
                "Income by category", "No income in this period",
                "Expenses by category", "No expenses in this period",
                new FilaDeCategoria("Category", "Total", "%", "Transactions"),
                List.of(new FilaDeCategoria("Salario", "5,300,000 COP", "100.0%", "1")),
                List.of(new FilaDeCategoria("Mercado", "1,200,500.75 COP", "96.7%", "1"),
                        new FilaDeCategoria("Viajes", "41,000 COP", "3.3%", "1")),
                "Details",
                new FilaDelDetalle("Date", "Type", "Description", "Category", "Account", "Amount", "Account amount",
                        false),
                List.of(new FilaDelDetalle("10/20/2026", "Expense", "Gasto", "Viajes", "Billetera USD", "41,000 COP",
                                "10 USD", false),
                        new FilaDelDetalle("10/15/2026", "Expense", "Gasto", "Mercado", "Efectivo", "1,200,500.75 COP",
                                "", false),
                        new FilaDelDetalle("10/05/2026", "Income", "Ingreso", "Salario", "Efectivo", "5,300,000 COP",
                                "", true)),
                "Page {0} of {1}"));
    }

    @Test
    void laGraficaEnEspanolTraeTituloEjesSeriesFormatoYMontosDeCadaDia() {
        Grafica grafica = es.vista(delMes()).grafica();

        assertThat(grafica.titulo()).isEqualTo("Ingresos y gastos en el período");
        assertThat(grafica.ejeX()).isEqualTo("Día");
        assertThat(grafica.ejeY()).isEqualTo("COP");
        assertThat(grafica.serieDeIngresos()).isEqualTo("Ingresos");
        assertThat(grafica.serieDeGastos()).isEqualTo("Gastos");
        assertThat(grafica.formatoDeMontos()).isEqualTo(NumberFormat.DOT_COMMA);
        assertThat(grafica.puntos()).hasSize(31);
        assertThat(grafica.puntos().getFirst().rotulo()).isEqualTo("01/10");
        assertThat(grafica.puntos().get(30).rotulo()).isEqualTo("31/10");
        assertPunto(grafica.puntos().get(0), "01/10", "0", "0");
        assertPunto(grafica.puntos().get(4), "05/10", "5300000", "0");
        assertPunto(grafica.puntos().get(14), "15/10", "0", "1200500.75");
        assertPunto(grafica.puntos().get(19), "20/10", "0", "41000");
    }

    @Test
    void laGraficaEnInglesTraeSusTextosYLaFechaMesDia() {
        Grafica grafica = en.vista(delMes()).grafica();

        assertThat(grafica.titulo()).isEqualTo("Income and expenses over the period");
        assertThat(grafica.ejeX()).isEqualTo("Day");
        assertThat(grafica.ejeY()).isEqualTo("COP");
        assertThat(grafica.serieDeIngresos()).isEqualTo("Income");
        assertThat(grafica.serieDeGastos()).isEqualTo("Expenses");
        assertThat(grafica.formatoDeMontos()).isEqualTo(NumberFormat.COMMA_DOT);
        assertThat(grafica.puntos().getFirst().rotulo()).isEqualTo("10/01");
        assertPunto(grafica.puntos().get(4), "10/05", "5300000", "0");
    }

    @Test
    void unRangoQueCruzaDeAnioRotulaConElAnioDeDosDigitos() {
        ResumenGeneral resumen = ResumenGeneral.de(LocalDate.of(2026, 12, 15), LocalDate.of(2027, 1, 15), datos());

        assertThat(es.vista(resumen).grafica().puntos().getFirst().rotulo()).isEqualTo("15/12/26");
        assertThat(es.vista(resumen).grafica().puntos().getLast().rotulo()).isEqualTo("15/01/27");
        assertThat(en.vista(resumen).grafica().puntos().getFirst().rotulo()).isEqualTo("12/15/26");
    }

    @Test
    void unRangoDeSemanasRotulaElPrimerDiaDeCadaPeriodo() {
        ResumenGeneral resumen = ResumenGeneral.de(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31), datos());

        Grafica grafica = es.vista(resumen).grafica();

        assertThat(grafica.ejeX()).isEqualTo("Semana");
        assertThat(en.vista(resumen).grafica().ejeX()).isEqualTo("Week");
        assertThat(grafica.puntos()).hasSize(14);
        assertThat(grafica.puntos().get(0).rotulo()).isEqualTo("01/10");
        assertThat(grafica.puntos().get(1).rotulo()).isEqualTo("05/10");
        assertThat(grafica.puntos().get(13).rotulo()).isEqualTo("28/12");
    }

    @Test
    void unRangoDeMasDeUnAnioRotulaPorMesConElAnio() {
        ResumenGeneral resumen = ResumenGeneral.de(LocalDate.of(2026, 1, 15), LocalDate.of(2027, 3, 10), datos());
        DateTimeFormatter mesEs = DateTimeFormatter.ofPattern("MMM yyyy", Locale.forLanguageTag("es-CO"));
        DateTimeFormatter mesEn = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US);

        Grafica enEspanol = es.vista(resumen).grafica();
        Grafica enIngles = en.vista(resumen).grafica();

        assertThat(enEspanol.ejeX()).isEqualTo("Mes");
        assertThat(enIngles.ejeX()).isEqualTo("Month");
        assertThat(enEspanol.puntos()).hasSize(15);
        assertThat(enEspanol.puntos().getFirst().rotulo()).isEqualTo(mesEs.format(LocalDate.of(2026, 1, 15)));
        assertThat(enEspanol.puntos().getLast().rotulo()).isEqualTo(mesEs.format(LocalDate.of(2027, 3, 1)));
        assertThat(enIngles.puntos().getFirst().rotulo()).isEqualTo(mesEn.format(LocalDate.of(2026, 1, 15)));
        assertThat(enIngles.puntos().getFirst().rotulo()).contains("Jan").contains("2026");
    }

    @Test
    void unRangoVacioTraeLaGraficaConTodosSusPuntosEnCero() {
        Grafica grafica = es.vista(vacio()).grafica();

        assertThat(grafica.puntos()).hasSize(31).allSatisfy(p -> {
            assertThat(p.ingresos()).isEqualByComparingTo("0");
            assertThat(p.gastos()).isEqualByComparingTo("0");
        });
    }

    private static void assertPunto(PuntoDeLaGrafica punto, String rotulo, String ingresos, String gastos) {
        assertThat(punto.rotulo()).isEqualTo(rotulo);
        assertThat(punto.ingresos()).isEqualByComparingTo(ingresos);
        assertThat(punto.gastos()).isEqualByComparingTo(gastos);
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
        assertThat(enEspanol.netoNegativo()).isFalse();
        assertThat(enEspanol.movimientos()).isEqualTo("0");
        assertThat(enEspanol.categoriasDeIngreso()).isEmpty();
        assertThat(enEspanol.categoriasDeGasto()).isEmpty();
        assertThat(enEspanol.detalle()).isEmpty();
        assertThat(enIngles.aviso()).isEqualTo("There is no income or expense in the selected range.");
    }

    @Test
    void unNetoNegativoMarcaLaVista() {
        ResumenGeneral soloGastos = ResumenGeneral.de(DESDE, HASTA,
                datos(gasto(MERCADO_ID, "Mercado", "620000.0000", "2026-10-15T15:00:00Z")));

        assertThat(es.vista(soloGastos).netoNegativo()).isTrue();
        assertThat(es.vista(soloGastos).neto()).isEqualTo("-620.000 COP");
        assertThat(es.vista(delMes()).netoNegativo()).isFalse();
    }

    @Test
    void enInglesConFormatosCruzadosEscribeTextosEnInglesYFechasYNumerosDelUsuario() {
        TextosDelResumen cruzado = textos("en", DateFormat.DMY, NumberFormat.DOT_COMMA);

        VistaDelResumen vista = cruzado.vista(delMes());

        assertThat(vista.titulo()).isEqualTo("General summary");
        assertThat(vista.rango()).isEqualTo("01/10/2026 – 31/10/2026");
        assertThat(fechasDelDetalle(vista)).containsExactly("20/10/2026", "15/10/2026", "05/10/2026");
        assertThat(vista.detalle().get(1).monto()).isEqualTo("1.200.500,75 COP");
        assertThat(vista.categoriasDeGasto().getFirst().porcentaje()).isEqualTo("96,7%");
        assertThat(vista.grafica().puntos().getFirst().rotulo()).isEqualTo("01/10");
        assertThat(vista.grafica().formatoDeMontos()).isEqualTo(NumberFormat.DOT_COMMA);
        assertThat(cruzado.archivo(DESDE, HASTA)).isEqualTo("summary-2026-10-01-2026-10-31.pdf");
    }

    @Test
    void enEspanolConFormatosCruzadosEscribeTextosEnEspanolYFechasYNumerosDelUsuario() {
        TextosDelResumen cruzado = textos("es", DateFormat.MDY, NumberFormat.COMMA_DOT);

        VistaDelResumen vista = cruzado.vista(delMes());

        assertThat(vista.titulo()).isEqualTo("Resumen general");
        assertThat(vista.rango()).isEqualTo("10/01/2026 – 10/31/2026");
        assertThat(fechasDelDetalle(vista)).containsExactly("10/20/2026", "10/15/2026", "10/05/2026");
        assertThat(vista.detalle().get(1).monto()).isEqualTo("1,200,500.75 COP");
        assertThat(vista.categoriasDeGasto().getFirst().porcentaje()).isEqualTo("96.7%");
        assertThat(vista.grafica().puntos().getFirst().rotulo()).isEqualTo("10/01");
        assertThat(vista.grafica().formatoDeMontos()).isEqualTo(NumberFormat.COMMA_DOT);
        assertThat(cruzado.archivo(DESDE, HASTA)).isEqualTo("resumen-2026-10-01-2026-10-31.pdf");
    }

    @Test
    void conIsoElRangoYElDetalleVanEnIsoYElRotuloEnDiaMes() {
        VistaDelResumen vista = textos("es", DateFormat.ISO, NumberFormat.DOT_COMMA).vista(delMes());

        assertThat(vista.rango()).isEqualTo("2026-10-01 – 2026-10-31");
        assertThat(fechasDelDetalle(vista)).contains("2026-10-15");
        assertThat(vista.grafica().puntos().getFirst().rotulo()).isEqualTo("01/10");
    }

    @Test
    void conDmyTextElMesSigueElIdiomaDelUsuario() {
        VistaDelResumen enEspanol = textos("es", DateFormat.DMY_TEXT, NumberFormat.DOT_COMMA).vista(delMes());
        VistaDelResumen enIngles = textos("en", DateFormat.DMY_TEXT, NumberFormat.DOT_COMMA).vista(delMes());

        assertThat(enEspanol.rango()).isEqualTo("01/oct/2026 – 31/oct/2026");
        assertThat(fechasDelDetalle(enEspanol)).contains("15/oct/2026");
        assertThat(enEspanol.grafica().puntos().getFirst().rotulo()).isEqualTo("01/10");
        assertThat(enIngles.rango()).isEqualTo("01/Oct/2026 – 31/Oct/2026");
        assertThat(fechasDelDetalle(enIngles)).contains("15/Oct/2026");
        assertThat(enIngles.grafica().puntos().getFirst().rotulo()).isEqualTo("01/10");
    }

    @Test
    void elOrdenDelRotuloDeDiaSigueElFormatoDeFechaYNoElIdiomaAlCruzarDeAnio() {
        ResumenGeneral resumen = ResumenGeneral.de(LocalDate.of(2026, 12, 15), LocalDate.of(2027, 1, 15), datos());

        assertThat(textos("en", DateFormat.DMY, NumberFormat.COMMA_DOT).vista(resumen).grafica().puntos().getFirst()
                .rotulo()).isEqualTo("15/12/26");
        assertThat(textos("es", DateFormat.MDY, NumberFormat.DOT_COMMA).vista(resumen).grafica().puntos().getFirst()
                .rotulo()).isEqualTo("12/15/26");
    }

    @Test
    void losRotulosDeMesSiguenElIdiomaYNoElFormatoDeFecha() {
        ResumenGeneral resumen = ResumenGeneral.de(LocalDate.of(2026, 1, 15), LocalDate.of(2027, 3, 10), datos());
        DateTimeFormatter mesEs = DateTimeFormatter.ofPattern("MMM yyyy", Locale.forLanguageTag("es-CO"));

        Grafica enIngles = textos("en", DateFormat.DMY, NumberFormat.DOT_COMMA).vista(resumen).grafica();
        Grafica enEspanol = textos("es", DateFormat.MDY, NumberFormat.COMMA_DOT).vista(resumen).grafica();

        assertThat(enIngles.puntos().getFirst().rotulo()).contains("Jan").contains("2026");
        assertThat(enEspanol.puntos().getFirst().rotulo()).isEqualTo(mesEs.format(LocalDate.of(2026, 1, 15)));
    }

    @Test
    void elNombreDelArchivoLlevaLasFechasIsoYElIdiomaDelUsuario() {
        assertThat(es.archivo(DESDE, HASTA)).isEqualTo("resumen-2026-10-01-2026-10-31.pdf");
        assertThat(en.archivo(DESDE, HASTA)).isEqualTo("summary-2026-10-01-2026-10-31.pdf");
    }
}
