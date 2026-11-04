package com.oscargabriel.financeapp.reportes.infrastructure.adapter.out.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import org.jfree.chart.ChartRenderingInfo;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.axis.NumberTickUnit;
import org.jfree.chart.plot.XYPlot;
import org.jfree.data.xy.XYDataset;
import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.Grafica;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.PuntoDeLaGrafica;
import com.oscargabriel.financeapp.reportes.support.VistaMother;

import net.sf.jasperreports.engine.DefaultJasperReportsContext;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.fonts.FontUtil;

class GraficaDelResumenTest {

    private static final int ANCHO = 515;
    private static final int ALTO = 220;
    private static final int MAXIMO_DE_ROTULOS = 8;

    private final Font letra = letra();
    private final PaletaDeLaGrafica paleta = paleta();

    @Test
    void usaLosColoresDeLaPaleta() {
        JFreeChart grafica = GraficaDelResumen.crear(VistaMother.conGrafica(5, false).grafica(), letra, paleta);

        XYPlot plot = grafica.getXYPlot();
        Color rotulos = new Color(0x56636A);
        assertThat(plot.getRenderer().getSeriesPaint(0)).isEqualTo(new Color(0x2E9E6A));
        assertThat(plot.getRenderer().getSeriesPaint(1)).isEqualTo(new Color(0xD4683A));
        assertThat(plot.getDomainGridlinePaint()).isEqualTo(new Color(0xE2E8E9));
        assertThat(plot.getRangeGridlinePaint()).isEqualTo(new Color(0xE2E8E9));
        assertThat(plot.getDomainAxis().getTickLabelPaint()).isEqualTo(rotulos);
        assertThat(plot.getDomainAxis().getLabelPaint()).isEqualTo(rotulos);
        assertThat(plot.getRangeAxis().getTickLabelPaint()).isEqualTo(rotulos);
        assertThat(plot.getRangeAxis().getLabelPaint()).isEqualTo(rotulos);
        assertThat(grafica.getLegend().getItemPaint()).isEqualTo(rotulos);
    }

    @Test
    void con62PuntosElEjeXRotulaCadaOchoPuntosYElRotuloEsElDelIndice() {
        Grafica datos = VistaMother.conGrafica(62, false).grafica();

        NumberAxis ejeX = ejeX(GraficaDelResumen.crear(datos, letra, paleta));

        NumberTickUnit unidad = (NumberTickUnit) ejeX.getTickUnit();
        assertThat(unidad.getSize()).isEqualTo(8);
        assertThat(IntStream.iterate(0, i -> i < 62, i -> i + 8).count()).isEqualTo(8);
        for (int i = 0; i < 62; i += 8) {
            assertThat(unidad.valueToString(i)).isEqualTo(datos.puntos().get(i).rotulo());
        }
        assertThat(ejeX.getLowerBound()).isEqualTo(-0.5);
        assertThat(ejeX.getUpperBound()).isEqualTo(61.5);
    }

    @Test
    void con5PuntosElEjeXRotulaLosCinco() {
        Grafica datos = VistaMother.conGrafica(5, false).grafica();

        NumberTickUnit unidad = (NumberTickUnit) ejeX(GraficaDelResumen.crear(datos, letra, paleta)).getTickUnit();

        assertThat(unidad.getSize()).isEqualTo(1);
        for (int i = 0; i < 5; i++) {
            assertThat(unidad.valueToString(i)).isEqualTo(datos.puntos().get(i).rotulo());
        }
    }

    @Test
    void lasSeriesYLosEjesLlevanLosNombresDeLaVista() {
        Grafica datos = VistaMother.conGrafica(5, false).grafica();

        JFreeChart grafica = GraficaDelResumen.crear(datos, letra, paleta);

        XYPlot plot = grafica.getXYPlot();
        XYDataset serie = plot.getDataset();
        assertThat(serie.getSeriesCount()).isEqualTo(2);
        assertThat(serie.getSeriesKey(0)).isEqualTo("Ingresos");
        assertThat(serie.getSeriesKey(1)).isEqualTo("Gastos");
        assertThat(plot.getDomainAxis().getLabel()).isEqualTo("Día");
        assertThat(plot.getRangeAxis().getLabel()).isEqualTo("COP");
        assertThat(serie.getYValue(0, 1)).isEqualTo(1_000_000d);
        assertThat(serie.getYValue(1, 1)).isEqualTo(250_000d);
        assertThat(grafica.getTitle()).isNull();
        assertThat(grafica.getLegend()).isNotNull();
    }

    @Test
    void losNombresEnInglesSalenDeLaVista() {
        Grafica datos = VistaMother.conGrafica(5, true).grafica();

        XYPlot plot = GraficaDelResumen.crear(datos, letra, paleta).getXYPlot();

        assertThat(plot.getDataset().getSeriesKey(0)).isEqualTo("Income");
        assertThat(plot.getDataset().getSeriesKey(1)).isEqualTo("Expenses");
        assertThat(plot.getDomainAxis().getLabel()).isEqualTo("Day");
    }

    @Test
    void elEjeYFormateaConElLocaleDeLaVista() {
        NumberAxis es = (NumberAxis) GraficaDelResumen
                .crear(VistaMother.conGrafica(5, false).grafica(), letra, paleta).getXYPlot().getRangeAxis();
        NumberAxis en = (NumberAxis) GraficaDelResumen.crear(VistaMother.conGrafica(5, true).grafica(), letra, paleta)
                .getXYPlot().getRangeAxis();

        assertThat(es.getNumberFormatOverride().format(1_500_000)).isEqualTo("1.500.000");
        assertThat(en.getNumberFormatOverride().format(1_500_000)).isEqualTo("1,500,000");
        assertThat(es.getNumberFormatOverride().format(1234.5678)).isEqualTo("1.234,57");
    }

    @Test
    void elEjeYSigueElFormatoDeNumerosYNoElIdiomaDeLosTextos() {
        Grafica enIngles = VistaMother.conGrafica(5, true).grafica();
        Grafica enEspanol = VistaMother.conGrafica(5, false).grafica();
        NumberAxis inglesConPunto = (NumberAxis) GraficaDelResumen.crear(
                new Grafica(enIngles.titulo(), enIngles.ejeX(), enIngles.ejeY(), enIngles.serieDeIngresos(),
                        enIngles.serieDeGastos(), NumberFormat.DOT_COMMA, enIngles.puntos()),
                letra, paleta).getXYPlot().getRangeAxis();
        NumberAxis espanolConComa = (NumberAxis) GraficaDelResumen.crear(
                new Grafica(enEspanol.titulo(), enEspanol.ejeX(), enEspanol.ejeY(), enEspanol.serieDeIngresos(),
                        enEspanol.serieDeGastos(), NumberFormat.COMMA_DOT, enEspanol.puntos()),
                letra, paleta).getXYPlot().getRangeAxis();

        assertThat(inglesConPunto.getNumberFormatOverride().format(1_500_000)).isEqualTo("1.500.000");
        assertThat(inglesConPunto.getNumberFormatOverride().format(1500.25)).isEqualTo("1.500,25");
        assertThat(espanolConComa.getNumberFormatOverride().format(1_500_000)).isEqualTo("1,500,000");
    }

    @Test
    void conUnSoloPuntoSeDibujaSinExcepcion() {
        JFreeChart grafica = GraficaDelResumen.crear(VistaMother.conGrafica(1, false).grafica(), letra, paleta);

        assertThatCode(() -> grafica.createBufferedImage(ANCHO, ALTO)).doesNotThrowAnyException();
    }

    @Test
    void conTodoEnCeroSeDibujaSinExcepcion() {
        Grafica enCero = VistaMother.vacia().grafica();

        JFreeChart grafica = GraficaDelResumen.crear(enCero, letra, paleta);

        assertThat(enCero.puntos()).allSatisfy(p -> assertThat(p.ingresos().signum() + p.gastos().signum()).isZero());
        assertThatCode(() -> grafica.createBufferedImage(ANCHO, ALTO)).doesNotThrowAnyException();
    }

    @Test
    void conTodoEnCeroElEjeYVaDeCeroAUnMaximoPositivoYSusRotulosNoSeRepitenNiLlevanMenosCero() {
        JFreeChart grafica = GraficaDelResumen.crear(VistaMother.vacia().grafica(), letra, paleta);

        grafica.createBufferedImage(ANCHO, ALTO, new ChartRenderingInfo());

        NumberAxis ejeY = (NumberAxis) grafica.getXYPlot().getRangeAxis();
        assertThat(ejeY.getLowerBound()).isZero();
        assertThat(ejeY.getUpperBound()).isGreaterThan(0);
        List<String> rotulos = rotulosVisibles(ejeY);
        assertThat(rotulos).hasSizeGreaterThan(1).doesNotHaveDuplicates().noneMatch(r -> r.contains("-0"));
    }

    @Test
    void conDatosElEjeYNoBajaDeCero() {
        JFreeChart grafica = GraficaDelResumen.crear(VistaMother.conGrafica(5, false).grafica(), letra, paleta);

        grafica.createBufferedImage(ANCHO, ALTO, new ChartRenderingInfo());

        NumberAxis ejeY = (NumberAxis) grafica.getXYPlot().getRangeAxis();
        assertThat(ejeY.getLowerBound()).isZero();
        assertThat(ejeY.getUpperBound()).isGreaterThanOrEqualTo(3_000_000d);
    }

    private static List<String> rotulosVisibles(NumberAxis eje) {
        NumberTickUnit unidad = (NumberTickUnit) eje.getTickUnit();
        List<String> rotulos = new java.util.ArrayList<>();
        for (double v = Math.ceil(eje.getLowerBound() / unidad.getSize()) * unidad.getSize();
                v <= eje.getUpperBound() + 1e-9; v += unidad.getSize()) {
            rotulos.add(unidad.valueToString(v));
        }
        return rotulos;
    }

    @Test
    void losRotulosMasLargosDeCadaAgrupacionNoSePisan() {
        Locale es = Locale.forLanguageTag("es-CO");
        String mes = IntStream.rangeClosed(1, 12)
                .mapToObj(m -> LocalDate.of(2026, m, 1).format(DateTimeFormatter.ofPattern("MMM yyyy", es)))
                .max(Comparator.comparingInt(this::ancho)).orElseThrow();

        assertThat(cabenSinPisarse("30/12/26", 62)).isTrue();
        assertThat(cabenSinPisarse("30/12/26", 53)).isTrue();
        assertThat(cabenSinPisarse(mes, 240)).isTrue();
    }

    private boolean cabenSinPisarse(String rotulo, int puntos) {
        List<PuntoDeLaGrafica> serie = IntStream.range(0, puntos)
                .mapToObj(i -> new PuntoDeLaGrafica(rotulo, java.math.BigDecimal.valueOf(i * 1_000L),
                        java.math.BigDecimal.ZERO))
                .toList();
        Grafica base = VistaMother.conGrafica(1, false).grafica();
        Grafica datos = new Grafica(base.titulo(), base.ejeX(), base.ejeY(), base.serieDeIngresos(),
                base.serieDeGastos(), base.formatoDeMontos(), serie);
        JFreeChart grafica = GraficaDelResumen.crear(datos, letra, paleta);

        ChartRenderingInfo info = new ChartRenderingInfo();
        grafica.createBufferedImage(ANCHO, ALTO, info);
        double areaDeDatos = info.getPlotInfo().getDataArea().getWidth();
        double paso = ((NumberTickUnit) ejeX(grafica).getTickUnit()).getSize();
        long visibles = (long) Math.ceil(puntos / paso);

        assertThat(visibles).isLessThanOrEqualTo(MAXIMO_DE_ROTULOS);
        return (long) ancho(rotulo) * visibles <= areaDeDatos;
    }

    private int ancho(String texto) {
        BufferedImage imagen = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        FontMetrics metricas = imagen.createGraphics().getFontMetrics(letra);
        return metricas.stringWidth(texto);
    }

    private static NumberAxis ejeX(JFreeChart grafica) {
        return (NumberAxis) grafica.getXYPlot().getDomainAxis();
    }

    private static PaletaDeLaGrafica paleta() {
        try {
            return PaletaDeLaGrafica.cargar();
        } catch (JRException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Font letra() {
        return FontUtil.getInstance(DefaultJasperReportsContext.getInstance())
                .getAwtFontFromBundles("DejaVu Sans", Font.PLAIN, 7f, Locale.ROOT, false);
    }
}
