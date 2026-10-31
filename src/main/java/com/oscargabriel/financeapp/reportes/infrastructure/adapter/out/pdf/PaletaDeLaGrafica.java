package com.oscargabriel.financeapp.reportes.infrastructure.adapter.out.pdf;

import java.awt.Color;
import java.net.URL;
import java.util.Arrays;

import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRStyle;
import net.sf.jasperreports.engine.xml.JRXmlTemplateLoader;

/**
 * Los cuatro colores de la grafica, leidos de {@code reportes/estilos-del-resumen.jrtx} (FIN-225, design.md,
 * decision 1): la grafica la dibuja JFreeChart en Java, no una plantilla, y asi sus colores no se repiten en una
 * constante que se separe de los de la hoja de estilos.
 */
record PaletaDeLaGrafica(Color ingresos, Color gastos, Color rejilla, Color rotulos) {

    private static final String HOJA = "/reportes/estilos-del-resumen.jrtx";

    static PaletaDeLaGrafica cargar() throws JRException {
        URL hoja = PaletaDeLaGrafica.class.getResource(HOJA);
        JRStyle[] estilos = JRXmlTemplateLoader.load(hoja).getStyles();
        return new PaletaDeLaGrafica(color(estilos, "GraficaIngresos"), color(estilos, "GraficaGastos"),
                color(estilos, "GraficaRejilla"), color(estilos, "Rotulo"));
    }

    private static Color color(JRStyle[] estilos, String nombre) {
        return Arrays.stream(estilos).filter(e -> nombre.equals(e.getName())).findFirst().orElseThrow().getForecolor();
    }
}
