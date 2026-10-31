package com.oscargabriel.financeapp.reportes.infrastructure.adapter.out.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.oscargabriel.financeapp.reportes.support.VistaMother;

import net.sf.jasperreports.components.table.TableComponent;
import net.sf.jasperreports.engine.JRComponentElement;
import net.sf.jasperreports.engine.JRDataset;
import net.sf.jasperreports.engine.JRDatasetParameter;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JRSubreport;
import net.sf.jasperreports.engine.JRSubreportParameter;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.JRPrintElement;
import net.sf.jasperreports.engine.JRPrintFrame;
import net.sf.jasperreports.engine.JRPrintImage;
import net.sf.jasperreports.engine.JRPrintPage;
import net.sf.jasperreports.engine.JRPrintText;
import net.sf.jasperreports.engine.JasperPrint;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

class ResumenJasperAdapterTest {

    private final ResumenJasperAdapter adapter = new ResumenJasperAdapter();

    @Test
    void generaUnPdfConElEncabezadoDeLaVistaEnEspanol() {
        StepVerifier.create(adapter.resumen(VistaMother.conMovimientos()))
                .assertNext(pdf -> {
                    assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
                    assertThat(textoDe(pdf)).contains("Resumen de movimientos", "Período",
                            "1 de octubre de 2026 – 31 de octubre de 2026", "Moneda", "COP", "Ingresos",
                            "5.300.000 COP", "Gastos", "1.241.500,75 COP", "Neto", "4.058.499,25 COP",
                            "Movimientos");
                })
                .verifyComplete();
    }

    @Test
    void dibujaLosDosBloquesDeCategorias() {
        StepVerifier.create(adapter.resumen(VistaMother.conMovimientos()))
                .assertNext(pdf -> assertThat(textoDe(pdf)).contains("Ingresos por categoría", "Gastos por categoría",
                        "Categoría", "Total", "%", "Salario", "100,0%", "Mercado", "96,7%", "Viajes", "3,3%",
                        "41.000 COP")
                        .doesNotContain("Sin ingresos en el período", "Sin gastos en el período"))
                .verifyComplete();
    }

    @Test
    void dibujaElTituloDeLaGraficaAntesDeLosBloquesDeCategorias() {
        StepVerifier.create(adapter.resumen(VistaMother.conMovimientos()))
                .assertNext(pdf -> {
                    String texto = textoDe(pdf);
                    assertThat(texto).contains("Ingresos y gastos en el período");
                    assertThat(texto.indexOf("Movimientos"))
                            .isLessThan(texto.indexOf("Ingresos y gastos en el período"));
                    assertThat(texto.indexOf("Ingresos y gastos en el período"))
                            .isLessThan(texto.indexOf("Ingresos por categoría"));
                })
                .verifyComplete();
    }

    @Test
    void generaElPdfConLaGraficaVaciaYConUnSoloPunto() {
        StepVerifier.create(adapter.resumen(VistaMother.vacia()).then(adapter.resumen(VistaMother.conGrafica(1, false))))
                .assertNext(pdf -> assertThat(pdf).isNotEmpty())
                .verifyComplete();
    }

    @Test
    void generaElPdfConLaGraficaEnInglesYConMuchosPuntos() {
        StepVerifier.create(adapter.resumen(VistaMother.conGrafica(62, true)))
                .assertNext(pdf -> assertThat(textoDe(pdf)).contains("Income and expenses over the period"))
                .verifyComplete();
    }

    @Test
    void dibujaElDetalleConSusColumnas() {
        StepVerifier.create(adapter.resumen(VistaMother.conMovimientos()))
                .assertNext(pdf -> assertThat(textoDe(pdf)).contains("Detalle de movimientos", "Fecha", "Tipo",
                        "Descripción", "Cuenta", "Monto", "Monto en la", "cuenta", "20/10/2026", "Pasajes a Cartagena",
                        "Billetera USD", "10 USD", "15/10/2026", "Mercado semanal", "Efectivo", "05/10/2026",
                        "Salario de octubre", "Ingreso"))
                .verifyComplete();
    }

    @Test
    void lasColumnasDelDetalleNoSePeganNiPartenLasPalabrasEnEspanol() {
        StepVerifier.create(adapter.resumen(VistaMother.conFilasLargas(false)))
                .assertNext(pdf -> assertThat(textoDe(pdf))
                        .contains("27/10/2026 Gasto", "Entretenimiento", "Mastercard Oro", "Cuenta en dólares",
                                "-1.241.500,75 COP")
                        .doesNotContain("2026Gasto", "2026Ingreso"))
                .verifyComplete();
    }

    @Test
    void lasColumnasDelDetalleNoSePeganNiPartenLasPalabrasEnIngles() {
        StepVerifier.create(adapter.resumen(VistaMother.conFilasLargas(true)))
                .assertNext(pdf -> assertThat(textoDe(pdf))
                        .contains("27/10/2026 Expense", "25/10/2026 Income")
                        .doesNotContain("2026Expense", "2026Income", "Expens\ne"))
                .verifyComplete();
    }

    @Test
    void unBloqueSinFilasMuestraSuLineaDeSinMovimientos() {
        StepVerifier.create(adapter.resumen(VistaMother.sinIngresos()))
                .assertNext(pdf -> assertThat(textoDe(pdf)).contains("Ingresos por categoría",
                        "Sin ingresos en el período", "Mercado")
                        .doesNotContain("Sin gastos en el período"))
                .verifyComplete();
    }

    @Test
    void conElRangoVacioSoloDibujaElEncabezadoYElAviso() {
        StepVerifier.create(adapter.resumen(VistaMother.vacia()))
                .assertNext(pdf -> assertThat(textoDe(pdf))
                        .contains("Resumen de movimientos", "Período", "No hay movimientos en el período seleccionado.")
                        .doesNotContain("Ingresos por categoría", "Gastos por categoría", "Sin ingresos en el período",
                                "Sin gastos en el período", "Detalle de movimientos", "Salario", "Mercado"))
                .verifyComplete();
    }

    @Test
    void conMuchasCategoriasLasTablasPasanDePaginaYConservanElOrden() {
        StepVerifier.create(adapter.resumen(VistaMother.conMuchasCategorias(60)))
                .assertNext(pdf -> {
                    String texto = textoDe(pdf);
                    assertThat(paginasDe(pdf)).isGreaterThan(2);
                    assertThat(texto).contains("Ingreso 001", "Ingreso 060", "Gasto 001", "Gasto 060",
                            "Pasajes a Cartagena");
                    assertThat(texto.indexOf("Resumen de movimientos"))
                            .isLessThan(texto.indexOf("Ingresos por categoría"));
                    assertThat(texto.indexOf("Ingreso 060")).isLessThan(texto.indexOf("Gastos por categoría"));
                    assertThat(texto.indexOf("Gasto 060")).isLessThan(texto.indexOf("Detalle de movimientos"));
                    assertThat(texto.indexOf("Detalle de movimientos")).isLessThan(texto.indexOf("Pasajes a Cartagena"));
                })
                .verifyComplete();
    }

    @Test
    void dosLlamadasReutilizanLaPlantillaCompilada() throws JRException {
        StepVerifier.create(adapter.resumen(VistaMother.conMovimientos()).then(adapter.resumen(VistaMother.vacia())))
                .expectNextCount(1)
                .verifyComplete();

        assertThat(adapter.plantillas()).isSameAs(adapter.plantillas());
    }

    @Test
    void losParametrosDelAdapterSonLosQueDeclaraLaPlantilla() throws JRException {
        var plantillas = adapter.plantillas();

        assertThat(adapter.parametros(plantillas, VistaMother.conMovimientos()).keySet())
                .as("mapa del adapter contra resumen-general.jrxml")
                .containsExactlyInAnyOrderElementsOf(declarados(plantillas.resumen().getParameters()));
    }

    @Test
    void elSubreportRecibeLosParametrosQueDeclaraSuPlantilla() throws JRException {
        var plantillas = adapter.plantillas();
        JRSubreport subreport = Arrays.stream(plantillas.resumen().getTitle().getElements())
                .filter(JRSubreport.class::isInstance).map(JRSubreport.class::cast).findFirst().orElseThrow();

        assertThat(Arrays.stream(subreport.getParameters()).map(JRSubreportParameter::getName).toList())
                .as("parametros del subreport contra resumen-categorias.jrxml")
                .containsExactlyInAnyOrderElementsOf(declarados(plantillas.categorias().getParameters()));
    }

    @Test
    void laTablaDeCategoriasRecibeLosParametrosQueDeclaraSuDataset() throws JRException {
        JasperReport categorias = adapter.plantillas().categorias();
        JRComponentElement elemento = Arrays.stream(categorias.getDetailSection().getBands()[0].getElements())
                .filter(JRComponentElement.class::isInstance).map(JRComponentElement.class::cast).findFirst()
                .orElseThrow();
        TableComponent tabla = (TableComponent) elemento.getComponent();
        JRDataset dataset = Arrays.stream(categorias.getDatasets()).filter(d -> d.getName().equals("categorias"))
                .findFirst().orElseThrow();

        assertThat(Arrays.stream(tabla.getDatasetRun().getParameters()).map(JRDatasetParameter::getName).toList())
                .as("parametros del datasetRun de la tabla contra el dataset categorias")
                .containsExactlyInAnyOrderElementsOf(declarados(dataset.getParameters()));
    }

    private static List<String> declarados(JRParameter[] parametros) {
        return Arrays.stream(parametros).filter(p -> !p.isSystemDefined()).map(JRParameter::getName).toList();
    }

    @Test
    void noBloqueaElHiloDesdeElQueSeSuscribe() {
        ResumenJasperAdapter nuevo = new ResumenJasperAdapter();

        StepVerifier.create(Mono.just(VistaMother.conMovimientos())
                        .publishOn(Schedulers.parallel())
                        .flatMap(nuevo::resumen))
                .assertNext(pdf -> assertThat(pdf).isNotEmpty())
                .verifyComplete();
    }

    @Test
    void losEncabezadosDeLasTablasDeCategoriasVanEnNegrita() throws JRException {
        List<Texto> textos = textosDe(vistaLlena(false));
        int desde = indiceDe(textos, "Ingresos por categoría");
        int hasta = indiceDe(textos, "Detalle de movimientos");

        List<Texto> encabezados = textos.subList(desde, hasta).stream()
                .filter(t -> List.of("Categoría", "Total", "%", "Movimientos").contains(t.texto()))
                .toList();

        assertThat(encabezados).hasSize(8).allSatisfy(t -> assertThat(t.fuente()).isEqualTo("DejaVu Sans Bold"));
    }

    @Test
    void elTituloDelDetalleQuedaJuntoASusEncabezados() throws JRException {
        List<Texto> textos = textosDe(vistaLlena(false));
        Texto titulo = textos.get(indiceDe(textos, "Detalle de movimientos"));
        Texto fecha = textos.get(indiceDe(textos, "Fecha"));

        assertThat(fecha.y() - titulo.fondo()).isLessThanOrEqualTo(6);
    }

    @Test
    void losEncabezadosDelDetalleNoTocanLaPrimeraFila() throws JRException {
        List<Texto> textos = textosDe(vistaLlena(false));
        Texto fecha = textos.get(indiceDe(textos, "Fecha"));
        Texto primera = textos.get(indiceDe(textos, "27/10/2026"));

        assertThat(primera.y() - fecha.fondo()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void elTituloDelDetalleNoQuedaSoloAlPieDeUnaPagina() throws JRException {
        var plantillas = adapter.plantillas();
        for (int porTipo = 1; porTipo <= 40; porTipo++) {
            List<Texto> textos = textosDe(adapter.llenar(plantillas, VistaMother.conMuchasCategorias(porTipo)));
            Texto titulo = textos.get(indiceDe(textos, "Detalle de movimientos"));
            Texto fecha = textos.get(indiceDe(textos, "Fecha"));
            Texto fila = textos.get(indiceDe(textos, "20/10/2026"));

            assertThat(fecha.pagina()).as("con %d categorías por tipo", porTipo).isEqualTo(titulo.pagina());
            assertThat(fila.pagina()).as("con %d categorías por tipo", porTipo).isEqualTo(titulo.pagina());
            assertThat(titulo.y()).as("con %d categorías por tipo", porTipo).isLessThan(fecha.y());
            assertThat(fecha.y()).as("con %d categorías por tipo", porTipo).isLessThan(fila.y());
        }
    }

    @Test
    void losEncabezadosDelDetalleSeRepitenSinElTitulo() throws JRException {
        List<Texto> textos = textosDe(adapter.llenar(adapter.plantillas(), VistaMother.conDetalleLargo(40)));
        int paginas = textos.stream().mapToInt(Texto::pagina).max().orElseThrow() + 1;

        assertThat(paginas).isGreaterThan(1);
        assertThat(textos.stream().filter(t -> t.texto().equals("Detalle de movimientos"))).hasSize(1);
        for (int pagina = 1; pagina < paginas; pagina++) {
            int actual = pagina;
            List<Texto> encabezados = textos.stream()
                    .filter(t -> t.pagina() == actual && t.texto().equals("Fecha")).toList();
            List<Texto> filas = textos.stream()
                    .filter(t -> t.pagina() == actual && t.texto().matches("\\d\\d/\\d\\d/\\d{4}")).toList();

            assertThat(encabezados).as("encabezados de la página %d", actual).hasSize(1);
            assertThat(filas).as("filas de la página %d", actual).isNotEmpty()
                    .allSatisfy(f -> assertThat(f.y()).isGreaterThan(encabezados.get(0).y()));
        }
    }

    @Test
    void unaFilaDeDosLineasNoSePegaALaSiguiente() throws JRException {
        List<Texto> textos = textosDe(vistaLlena(false));
        List<String> fechas = List.of("27/10/2026", "26/10/2026", "25/10/2026", "24/10/2026", "23/10/2026");

        assertThat(textos.get(indiceDe(textos, "Regalo de cumpleaños para la abuela")).alto()).isGreaterThan(14);
        for (int i = 0; i < fechas.size() - 1; i++) {
            Texto fila = textos.get(indiceDe(textos, fechas.get(i)));
            int fondo = textos.stream().filter(t -> t.y() == fila.y()).mapToInt(Texto::fondo).max().orElseThrow();
            Texto siguiente = textos.get(indiceDe(textos, fechas.get(i + 1)));

            assertThat(siguiente.y() - fondo).as("entre %s y %s", fechas.get(i), fechas.get(i + 1))
                    .isGreaterThanOrEqualTo(3);
        }
    }

    @Test
    void bancolombiaNominaCabeEnUnaLinea() throws JRException {
        List<Texto> textos = textosDe(vistaLlena(false));

        assertThat(textos.get(indiceDe(textos, "Bancolombia Nómina")).alto()).isEqualTo(14);
    }

    @Test
    void laDescripcionQuedaSeparadaDeLaCategoria() throws JRException {
        List<Texto> textos = textosDe(vistaLlena(false));
        Texto descripcion = textos.get(indiceDe(textos, "Mercado para el paseo"));
        Texto categoria = textos.stream()
                .filter(t -> t.texto().equals("Mercado") && t.y() == descripcion.y()).findFirst().orElseThrow();

        assertThat(categoria.x() - (descripcion.x() + descripcion.ancho())).isGreaterThanOrEqualTo(10);
    }

    @Test
    void laGraficaNoTocaElBloqueDeIngresos() throws JRException {
        JasperPrint impreso = vistaLlena(false);
        List<Texto> textos = textosDe(impreso);
        JRPrintImage grafica = impreso.getPages().get(0).getElements().stream()
                .filter(JRPrintImage.class::isInstance).map(JRPrintImage.class::cast).findFirst().orElseThrow();

        assertThat(textos.get(indiceDe(textos, "Ingresos por categoría")).y())
                .isGreaterThanOrEqualTo(grafica.getY() + grafica.getHeight() + 6);
    }

    @Test
    void laMaquetacionDelDetalleSeSostieneEnIngles() throws JRException {
        List<Texto> textos = textosDe(vistaLlena(true));
        Texto encabezado = textos.get(indiceDe(textos, "Amount in account"));

        assertThat(encabezado.altoDelTexto()).isLessThanOrEqualTo(encabezado.alto());
        assertThat(textos.get(indiceDe(textos, "Bancolombia Nómina")).alto()).isEqualTo(14);
    }

    private JasperPrint vistaLlena(boolean ingles) throws JRException {
        return adapter.llenar(adapter.plantillas(), VistaMother.conFilasLargas(ingles));
    }

    private static int indiceDe(List<Texto> textos, String texto) {
        for (int i = 0; i < textos.size(); i++) {
            if (textos.get(i).texto().equals(texto)) {
                return i;
            }
        }
        throw new AssertionError("No hay un texto «" + texto + "» en el PDF: " + textos.stream().map(Texto::texto).toList());
    }

    private static List<Texto> textosDe(JasperPrint impreso) {
        List<Texto> textos = new ArrayList<>();
        List<JRPrintPage> paginas = impreso.getPages();
        for (int i = 0; i < paginas.size(); i++) {
            aplanar(paginas.get(i).getElements(), i, 0, 0, textos);
        }
        return textos;
    }

    private static void aplanar(List<JRPrintElement> elementos, int pagina, int x, int y, List<Texto> salida) {
        for (JRPrintElement elemento : elementos) {
            if (elemento instanceof JRPrintFrame marco) {
                aplanar(marco.getElements(), pagina, x + marco.getX(), y + marco.getY(), salida);
            } else if (elemento instanceof JRPrintText texto) {
                salida.add(new Texto(pagina, texto.getFullText(), x + texto.getX(), y + texto.getY(), texto.getWidth(),
                        texto.getHeight(), (int) Math.ceil(texto.getTextHeight()), texto.getFontName()));
            }
        }
    }

    private record Texto(int pagina, String texto, int x, int y, int ancho, int alto, int altoDelTexto, String fuente) {
        int fondo() {
            return y + alto;
        }
    }

    private static int paginasDe(byte[] pdf) {
        try {
            return new PdfReader(pdf).getNumberOfPages();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String textoDe(byte[] pdf) {
        try {
            PdfReader lector = new PdfReader(pdf);
            PdfTextExtractor extractor = new PdfTextExtractor(lector);
            StringBuilder texto = new StringBuilder();
            for (int pagina = 1; pagina <= lector.getNumberOfPages(); pagina++) {
                texto.append(extractor.getTextFromPage(pagina)).append('\n');
            }
            return texto.toString();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
