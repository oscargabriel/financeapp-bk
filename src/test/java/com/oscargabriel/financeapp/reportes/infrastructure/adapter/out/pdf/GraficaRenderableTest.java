package com.oscargabriel.financeapp.reportes.infrastructure.adapter.out.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

import com.oscargabriel.financeapp.reportes.support.VistaMother;

import net.sf.jasperreports.engine.DefaultJasperReportsContext;
import net.sf.jasperreports.engine.JRException;

class GraficaRenderableTest {

    private static final int ANCHO = 515;
    private static final int ALTO = 220;

    @Test
    void renderDibujaLaGraficaSobreElGraphics2D() throws JRException {
        GraficaRenderable renderable = new GraficaRenderable(VistaMother.conGrafica(30, false).grafica(),
                PaletaDeLaGrafica.cargar());
        BufferedImage imagen = new BufferedImage(ANCHO, ALTO, BufferedImage.TYPE_INT_RGB);
        Graphics2D grafico = imagen.createGraphics();
        grafico.setColor(Color.MAGENTA);
        grafico.fillRect(0, 0, ANCHO, ALTO);

        renderable.render(DefaultJasperReportsContext.getInstance(), grafico, new Rectangle2D.Double(0, 0, ANCHO, ALTO));
        grafico.dispose();

        long distintosDelFondo = 0;
        for (int x = 0; x < ANCHO; x++) {
            for (int y = 0; y < ALTO; y++) {
                if (imagen.getRGB(x, y) != Color.MAGENTA.getRGB()) {
                    distintosDelFondo++;
                }
            }
        }
        assertThat(distintosDelFondo).isGreaterThan((long) ANCHO * ALTO / 2);
    }
}
