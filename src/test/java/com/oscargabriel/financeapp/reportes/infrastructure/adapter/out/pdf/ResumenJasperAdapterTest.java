package com.oscargabriel.financeapp.reportes.infrastructure.adapter.out.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.oscargabriel.financeapp.reportes.support.VistaMother;

import net.sf.jasperreports.engine.JRException;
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

        assertThat(adapter.plantilla()).isSameAs(adapter.plantilla());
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
