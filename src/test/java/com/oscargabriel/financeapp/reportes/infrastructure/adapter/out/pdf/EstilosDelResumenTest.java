package com.oscargabriel.financeapp.reportes.infrastructure.adapter.out.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import net.sf.jasperreports.engine.JRStyle;
import net.sf.jasperreports.engine.type.ModeEnum;
import net.sf.jasperreports.engine.xml.JRXmlTemplateLoader;

/** La hoja de estilos es la unica fuente de colores del resumen (FIN-225, design.md, decision 1). */
class EstilosDelResumenTest {

    private static final String HOJA = "/reportes/estilos-del-resumen.jrtx";
    private static final double CONTRASTE_MINIMO = 4.5;

    private final Map<String, JRStyle> estilos = cargar();

    @Test
    void cadaEstiloTieneElColorDelTokenDelFront() {
        assertThat(estilos.get("Base").isDefault()).isTrue();
        assertThat(forecolor("Base")).isEqualTo(color(0x1B2427));
        assertThat(forecolor("Negrita")).isEqualTo(color(0x1B2427));
        assertThat(forecolor("Rotulo")).isEqualTo(color(0x56636A));
        assertThat(forecolor("TituloDeSeccion")).isEqualTo(color(0x0D6E6A));
        assertThat(backcolor("Banda")).isEqualTo(color(0x143A40));
        assertThat(forecolor("TituloSobreBanda")).isEqualTo(color(0xFFFFFF));
        assertThat(forecolor("RotuloSobreBanda")).isEqualTo(color(0xA9C4C4));
        assertThat(forecolor("ValorSobreBanda")).isEqualTo(color(0xFFFFFF));
        assertThat(forecolor("MontoPositivoSobreBanda")).isEqualTo(color(0x4FC98D));
        assertThat(forecolor("MontoNegativoSobreBanda")).isEqualTo(color(0xFF9B8F));
        assertThat(backcolor("CabeceraDeTabla")).isEqualTo(color(0xF1F4F4));
        assertThat(estilos.get("CabeceraDeTabla").getLineBox().getBottomPen().getLineColor())
                .isEqualTo(color(0xE2E8E9));
        assertThat(backcolor("FondoDeCabecera")).isEqualTo(color(0xF1F4F4));
        assertThat(forecolor("LineaDeTabla")).isEqualTo(color(0xE2E8E9));
        assertThat(backcolor("FilaAlterna")).isEqualTo(color(0xF7F9F9));
        assertThat(forecolor("MontoDeIngreso")).isEqualTo(color(0x0B7A3E));
        assertThat(forecolor("GraficaIngresos")).isEqualTo(color(0x2E9E6A));
        assertThat(forecolor("GraficaGastos")).isEqualTo(color(0xD4683A));
        assertThat(forecolor("GraficaRejilla")).isEqualTo(color(0xE2E8E9));
        assertThat(estilos.get("Banda").getOwnMode()).isEqualTo(ModeEnum.OPAQUE);
        assertThat(estilos.get("CabeceraDeTabla").getOwnMode()).isEqualTo(ModeEnum.OPAQUE);
    }

    @Test
    void losTextosSobreFondoDeColorTienenContrasteSuficiente() {
        Color banda = backcolor("Banda");
        for (String nombre : new String[] { "TituloSobreBanda", "RotuloSobreBanda", "ValorSobreBanda",
                "MontoPositivoSobreBanda", "MontoNegativoSobreBanda" }) {
            assertThat(contraste(forecolor(nombre), banda)).as("contraste de %s sobre la banda", nombre)
                    .isGreaterThanOrEqualTo(CONTRASTE_MINIMO);
        }
        assertThat(contraste(forecolor("Negrita"), backcolor("FondoDeCabecera")))
                .as("contraste de Negrita sobre el fondo de la cabecera").isGreaterThanOrEqualTo(CONTRASTE_MINIMO);
    }

    @Test
    void lasPlantillasNoRepitenColores() throws IOException {
        Pattern hex = Pattern.compile("#[0-9A-Fa-f]{6}");

        for (String plantilla : new String[] { "/reportes/resumen-general.jrxml", "/reportes/resumen-categorias.jrxml" }) {
            try (InputStream in = EstilosDelResumenTest.class.getResourceAsStream(plantilla)) {
                assertThat(in).as(plantilla).isNotNull();
                assertThat(hex.matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8)).find())
                        .as("%s no lleva ningun color", plantilla).isFalse();
            }
        }
    }

    private static Map<String, JRStyle> cargar() {
        URL url = EstilosDelResumenTest.class.getResource(HOJA);
        assertThat(url).as(HOJA).isNotNull();
        return Arrays.stream(JRXmlTemplateLoader.load(url).getStyles())
                .collect(Collectors.toMap(JRStyle::getName, Function.identity()));
    }

    /** El color propio del estilo o, si no lo declara, el del estilo del que deriva. */
    private Color forecolor(String nombre) {
        JRStyle estilo = estilos.get(nombre);
        return estilo.getOwnForecolor() != null || estilo.getStyleNameReference() == null
                ? estilo.getOwnForecolor()
                : forecolor(estilo.getStyleNameReference());
    }

    private Color backcolor(String nombre) {
        JRStyle estilo = estilos.get(nombre);
        return estilo.getOwnBackcolor() != null || estilo.getStyleNameReference() == null
                ? estilo.getOwnBackcolor()
                : backcolor(estilo.getStyleNameReference());
    }

    private static Color color(int rgb) {
        return new Color(rgb);
    }

    /** Contraste de WCAG 2 entre dos colores. */
    private static double contraste(Color a, Color b) {
        double la = luminancia(a);
        double lb = luminancia(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminancia(Color c) {
        return 0.2126 * canal(c.getRed()) + 0.7152 * canal(c.getGreen()) + 0.0722 * canal(c.getBlue());
    }

    private static double canal(int valor) {
        double s = valor / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }
}
