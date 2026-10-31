package com.oscargabriel.financeapp.reportes.infrastructure.adapter.out.pdf;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDeCategoria;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDelDetalle;
import com.oscargabriel.financeapp.reportes.domain.port.out.GeneradorDePdfPort;

import net.sf.jasperreports.engine.JRDataSource;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Dibuja el resumen general con la plantilla {@code reportes/resumen-general.jrxml} (FIN-209, design.md, decisiones 4
 * y 5). Compilar y llenar leen recursos y fuentes: todo corre en {@code boundedElastic}, nunca en el hilo que
 * suscribe. Las dos plantillas (la principal y la de categorias, FIN-221) se compilan en la primera peticion y se
 * guardan, junto con la paleta de la grafica que se lee de la hoja de estilos (FIN-225).
 */
@Component
public class ResumenJasperAdapter implements GeneradorDePdfPort {

    private static final String RESUMEN = "/reportes/resumen-general.jrxml";
    private static final String CATEGORIAS = "/reportes/resumen-categorias.jrxml";

    record Plantillas(JasperReport resumen, JasperReport categorias, PaletaDeLaGrafica paleta) {
    }

    private volatile Plantillas compiladas;

    @Override
    public Mono<byte[]> resumen(VistaDelResumen vista) {
        return Mono.fromCallable(() -> exportar(llenar(plantillas(), vista)))
                .subscribeOn(Schedulers.boundedElastic());
    }

    Plantillas plantillas() throws JRException {
        Plantillas listas = compiladas;
        if (listas == null) {
            synchronized (this) {
                listas = compiladas;
                if (listas == null) {
                    listas = new Plantillas(compilar(RESUMEN), compilar(CATEGORIAS), PaletaDeLaGrafica.cargar());
                    compiladas = listas;
                }
            }
        }
        return listas;
    }

    private JasperReport compilar(String ruta) throws JRException {
        try (InputStream jrxml = ResumenJasperAdapter.class.getResourceAsStream(ruta)) {
            return JasperCompileManager.compileReport(jrxml);
        } catch (IOException e) {
            throw new JRException(e);
        }
    }

    JasperPrint llenar(Plantillas plantillas, VistaDelResumen vista) throws JRException {
        return JasperFillManager.fillReport(plantillas.resumen(), parametros(plantillas, vista),
                detalle(vista.detalle()));
    }

    // Los records no tienen getters de bean: JRBeanCollectionDataSource no lee sus campos, asi que las filas
    // viajan como mapas con el nombre de cada campo de la plantilla.
    private static JRDataSource categorias(List<FilaDeCategoria> filas) {
        return new JRMapCollectionDataSource(filas.stream()
                .<Map<String, ?>>map(f -> Map.of("nombre", f.nombre(), "total", f.total(),
                        "porcentaje", f.porcentaje(), "movimientos", f.movimientos()))
                .toList());
    }

    private static JRDataSource detalle(List<FilaDelDetalle> filas) {
        return new JRMapCollectionDataSource(filas.stream()
                .<Map<String, ?>>map(f -> Map.of("fecha", f.fecha(), "tipo", f.tipo(),
                        "descripcion", f.descripcion(), "categoria", f.categoria(), "cuenta", f.cuenta(),
                        "monto", f.monto(), "montoDeLaCuenta", f.montoDeLaCuenta(), "ingreso", f.ingreso()))
                .toList());
    }

    private static JRDataSource bloquesDeCategorias(VistaDelResumen vista) {
        return new JRMapCollectionDataSource(List.<Map<String, ?>>of(
                Map.of("titulo", vista.tituloDeIngresos(), "sinFilas", vista.sinIngresos(),
                        "filas", categorias(vista.categoriasDeIngreso())),
                Map.of("titulo", vista.tituloDeGastos(), "sinFilas", vista.sinGastos(),
                        "filas", categorias(vista.categoriasDeGasto()))));
    }

    Map<String, Object> parametros(Plantillas plantillas, VistaDelResumen vista) {
        Map<String, Object> p = new HashMap<>();
        p.put("titulo", vista.titulo());
        p.put("rangoRotulo", vista.rangoRotulo());
        p.put("rango", vista.rango());
        p.put("monedaRotulo", vista.monedaRotulo());
        p.put("moneda", vista.moneda());
        p.put("ingresosRotulo", vista.ingresosRotulo());
        p.put("ingresos", vista.ingresos());
        p.put("gastosRotulo", vista.gastosRotulo());
        p.put("gastos", vista.gastos());
        p.put("netoRotulo", vista.netoRotulo());
        p.put("neto", vista.neto());
        p.put("netoNegativo", vista.netoNegativo());
        p.put("movimientosRotulo", vista.movimientosRotulo());
        p.put("movimientos", vista.movimientos());
        p.put("grafica", new GraficaRenderable(vista.grafica(), plantillas.paleta()));
        p.put("tituloDeLaGrafica", vista.grafica().titulo());
        p.put("aviso", vista.aviso());
        p.put("vacio", vista.vacio());
        p.put("colNombre", vista.columnasDeCategoria().nombre());
        p.put("colTotal", vista.columnasDeCategoria().total());
        p.put("colPorcentaje", vista.columnasDeCategoria().porcentaje());
        p.put("colMovimientos", vista.columnasDeCategoria().movimientos());
        p.put("plantillaDeCategorias", plantillas.categorias());
        p.put("bloquesDeCategorias", bloquesDeCategorias(vista));
        p.put("tituloDelDetalle", vista.tituloDelDetalle());
        p.put("colFecha", vista.columnasDelDetalle().fecha());
        p.put("colTipo", vista.columnasDelDetalle().tipo());
        p.put("colDescripcion", vista.columnasDelDetalle().descripcion());
        p.put("colCategoria", vista.columnasDelDetalle().categoria());
        p.put("colCuenta", vista.columnasDelDetalle().cuenta());
        p.put("colMonto", vista.columnasDelDetalle().monto());
        p.put("colMontoDeLaCuenta", vista.columnasDelDetalle().montoDeLaCuenta());
        p.put("piePagina", vista.piePagina());
        return p;
    }

    private byte[] exportar(JasperPrint impreso) throws JRException {
        return JasperExportManager.exportReportToPdf(impreso);
    }
}
