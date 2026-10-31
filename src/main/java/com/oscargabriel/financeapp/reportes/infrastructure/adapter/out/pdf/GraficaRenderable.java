package com.oscargabriel.financeapp.reportes.infrastructure.adapter.out.pdf;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.Locale;

import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.Grafica;

import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperReportsContext;
import net.sf.jasperreports.engine.fonts.FontUtil;
import net.sf.jasperreports.renderers.AbstractRenderToImageAwareRenderer;
import net.sf.jasperreports.renderers.Graphics2DRenderable;

/**
 * Lo que la plantilla pinta en el {@code image} de la grafica (FIN-210, design.md, decisiones 3 y 4): Jasper llama a
 * {@link #render} con un {@code Graphics2D} del PDF y el rectangulo del elemento. La fuente sale de la extension de
 * Jasper y nunca por nombre de AWT: la imagen de Cloud Run no tiene fuentes del sistema.
 */
final class GraficaRenderable extends AbstractRenderToImageAwareRenderer implements Graphics2DRenderable {

    private static final long serialVersionUID = 1L;
    private static final String FUENTE = "DejaVu Sans";
    private static final float TAMANO = 7f;

    private final transient Grafica grafica;

    private final transient PaletaDeLaGrafica paleta;

    GraficaRenderable(Grafica grafica, PaletaDeLaGrafica paleta) {
        this.grafica = grafica;
        this.paleta = paleta;
    }

    @Override
    public void render(JasperReportsContext contexto, Graphics2D grafico, Rectangle2D area) throws JRException {
        Font letra = FontUtil.getInstance(contexto).getAwtFontFromBundles(FUENTE, Font.PLAIN, TAMANO, Locale.ROOT,
                false);
        GraficaDelResumen.crear(grafica, letra, paleta).draw(grafico, area);
    }
}
