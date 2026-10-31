package com.oscargabriel.financeapp.reportes.infrastructure.adapter.out.pdf;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.text.FieldPosition;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.util.List;

import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.axis.NumberTickUnit;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.chart.title.LegendTitle;
import org.jfree.chart.ui.RectangleEdge;
import org.jfree.data.RangeType;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.Grafica;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.PuntoDeLaGrafica;

/**
 * Arma el {@link JFreeChart} del resumen general (FIN-210, design.md, decision 3): ingresos y gastos por periodo, con
 * el indice del punto en X para que los rotulos salgan exactamente cada {@code paso} puntos.
 */
final class GraficaDelResumen {

    static final int MAXIMO_DE_ROTULOS = 8;

    /** Alto minimo del eje Y: con todo en cero el rango automatico seria diminuto y sus rotulos saldrian repetidos. */
    private static final double RANGO_MINIMO_DEL_EJE_Y = 10;

    private GraficaDelResumen() {
    }

    /** Los colores salen de la paleta (FIN-225); los gastos ademas van discontinuos y con otra marca. */
    static JFreeChart crear(Grafica grafica, Font letra, PaletaDeLaGrafica paleta) {
        XYPlot plot = new XYPlot(datos(grafica), ejeX(grafica, letra, paleta), ejeY(grafica, letra, paleta),
                renderer(paleta));
        plot.setBackgroundPaint(Color.WHITE);
        plot.setDomainGridlinePaint(paleta.rejilla());
        plot.setRangeGridlinePaint(paleta.rejilla());
        plot.setOutlineVisible(false);

        JFreeChart chart = new JFreeChart(null, letra, plot, false);
        chart.setBackgroundPaint(Color.WHITE);
        chart.setAntiAlias(true);
        LegendTitle leyenda = new LegendTitle(plot);
        leyenda.setItemFont(letra);
        leyenda.setItemPaint(paleta.rotulos());
        leyenda.setPosition(RectangleEdge.BOTTOM);
        chart.addLegend(leyenda);
        return chart;
    }

    private static XYSeriesCollection datos(Grafica grafica) {
        XYSeries ingresos = new XYSeries(grafica.serieDeIngresos());
        XYSeries gastos = new XYSeries(grafica.serieDeGastos());
        for (int i = 0; i < grafica.puntos().size(); i++) {
            PuntoDeLaGrafica punto = grafica.puntos().get(i);
            ingresos.add(i, punto.ingresos());
            gastos.add(i, punto.gastos());
        }
        XYSeriesCollection datos = new XYSeriesCollection();
        datos.addSeries(ingresos);
        datos.addSeries(gastos);
        return datos;
    }

    private static NumberAxis ejeX(Grafica grafica, Font letra, PaletaDeLaGrafica paleta) {
        int n = grafica.puntos().size();
        int paso = Math.max(1, (int) Math.ceil(n / (double) MAXIMO_DE_ROTULOS));
        NumberAxis eje = new NumberAxis(grafica.ejeX());
        eje.setAutoTickUnitSelection(false);
        eje.setTickUnit(new NumberTickUnit(paso, new RotuloPorIndice(grafica.puntos())));
        eje.setRange(-0.5, n - 0.5);
        eje.setTickLabelFont(letra);
        eje.setLabelFont(letra);
        eje.setTickLabelPaint(paleta.rotulos());
        eje.setLabelPaint(paleta.rotulos());
        return eje;
    }

    private static NumberAxis ejeY(Grafica grafica, Font letra, PaletaDeLaGrafica paleta) {
        NumberFormat formato = NumberFormat.getNumberInstance(grafica.formatoDeMontos());
        formato.setMaximumFractionDigits(2);
        NumberAxis eje = new NumberAxis(grafica.ejeY());
        eje.setAutoRangeIncludesZero(true);
        eje.setRangeType(RangeType.POSITIVE);
        eje.setAutoRangeMinimumSize(RANGO_MINIMO_DEL_EJE_Y);
        eje.setNumberFormatOverride(formato);
        eje.setTickLabelFont(letra);
        eje.setLabelFont(letra);
        eje.setTickLabelPaint(paleta.rotulos());
        eje.setLabelPaint(paleta.rotulos());
        return eje;
    }

    private static XYLineAndShapeRenderer renderer(PaletaDeLaGrafica paleta) {
        XYLineAndShapeRenderer renderer = new XYLineAndShapeRenderer(true, true);
        renderer.setSeriesPaint(0, paleta.ingresos());
        renderer.setSeriesPaint(1, paleta.gastos());
        renderer.setSeriesStroke(0, new BasicStroke(1.5f));
        renderer.setSeriesStroke(1, new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f,
                new float[] { 4f, 3f }, 0f));
        renderer.setSeriesShape(0, new Ellipse2D.Double(-2, -2, 4, 4));
        renderer.setSeriesShape(1, new Rectangle2D.Double(-2, -2, 4, 4));
        return renderer;
    }

    /** Un {@link NumberFormat} que traduce el indice de cada punto a su rotulo; fuera de la serie, vacio. */
    private static final class RotuloPorIndice extends NumberFormat {

        private final transient List<PuntoDeLaGrafica> puntos;

        RotuloPorIndice(List<PuntoDeLaGrafica> puntos) {
            this.puntos = puntos;
        }

        @Override
        public StringBuffer format(double numero, StringBuffer destino, FieldPosition posicion) {
            long indice = Math.round(numero);
            if (indice >= 0 && indice < puntos.size()) {
                destino.append(puntos.get((int) indice).rotulo());
            }
            return destino;
        }

        @Override
        public StringBuffer format(long numero, StringBuffer destino, FieldPosition posicion) {
            return format((double) numero, destino, posicion);
        }

        @Override
        public Number parse(String texto, ParsePosition posicion) {
            return null;
        }
    }
}
