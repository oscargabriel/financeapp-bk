package com.oscargabriel.financeapp.reportes.application.usecase;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;

import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.reportes.domain.model.CategoriaDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.MovimientoDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.ResumenGeneral;
import com.oscargabriel.financeapp.reportes.domain.model.TipoDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDeCategoria;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDelDetalle;

/**
 * Los textos del PDF del resumen general en el idioma que se pide (FIN-209, design.md, decision 3): los rotulos de las
 * claves reporte.resumen.* y los montos, fechas y porcentajes formateados, de modo que la plantilla solo dibuja
 * cadenas. es usa el formato de es-CO y en el de en-US.
 */
final class TextosDelResumen {

    private static final Locale COLOMBIA = Locale.forLanguageTag("es-CO");
    private static final int MAX_DECIMALES = 2;

    private final TextoTraducidoPort textos;
    private final Locale idioma;
    private final Locale formato;
    private final DateTimeFormatter fechaDelDetalle;
    private final DateTimeFormatter fechaDelRango;

    TextosDelResumen(TextoTraducidoPort textos, Locale idioma) {
        this.textos = textos;
        this.idioma = idioma;
        boolean ingles = "en".equals(idioma.getLanguage());
        this.formato = ingles ? Locale.US : COLOMBIA;
        this.fechaDelDetalle = DateTimeFormatter.ofPattern(ingles ? "MM/dd/yyyy" : "dd/MM/yyyy");
        this.fechaDelRango = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(formato);
    }

    VistaDelResumen vista(ResumenGeneral resumen) {
        return new VistaDelResumen(
                texto("reporte.resumen.titulo"),
                texto("reporte.resumen.rango"),
                fechaDelRango.format(resumen.desde()) + " – " + fechaDelRango.format(resumen.hasta()),
                texto("reporte.resumen.moneda"),
                resumen.moneda(),
                texto("reporte.resumen.ingresos"),
                dinero(resumen.ingresos(), resumen.moneda()),
                texto("reporte.resumen.gastos"),
                dinero(resumen.gastos(), resumen.moneda()),
                texto("reporte.resumen.neto"),
                dinero(resumen.neto(), resumen.moneda()),
                texto("reporte.resumen.movimientos"),
                entero(resumen.cantidad()),
                resumen.vacio() ? texto("reporte.resumen.vacio") : "",
                resumen.vacio(),
                texto("reporte.resumen.bloque.ingresos"),
                texto("reporte.resumen.sin-ingresos"),
                texto("reporte.resumen.bloque.gastos"),
                texto("reporte.resumen.sin-gastos"),
                new FilaDeCategoria(texto("reporte.resumen.columna.categoria"), texto("reporte.resumen.columna.total"),
                        texto("reporte.resumen.columna.porcentaje"), texto("reporte.resumen.columna.movimientos")),
                categorias(resumen.categoriasDeIngreso(), resumen.moneda()),
                categorias(resumen.categoriasDeGasto(), resumen.moneda()),
                texto("reporte.resumen.detalle"),
                new FilaDelDetalle(texto("reporte.resumen.columna.fecha"), texto("reporte.resumen.columna.tipo"),
                        texto("reporte.resumen.columna.descripcion"), texto("reporte.resumen.columna.categoria"),
                        texto("reporte.resumen.columna.cuenta"), texto("reporte.resumen.columna.monto"),
                        texto("reporte.resumen.columna.monto-cuenta")),
                resumen.movimientos().stream().map(m -> fila(m, resumen.moneda(), resumen.zona())).toList());
    }

    String archivo(LocalDate desde, LocalDate hasta) {
        return texto("reporte.resumen.archivo", desde.toString(), hasta.toString());
    }

    private List<FilaDeCategoria> categorias(List<CategoriaDelResumen> categorias, String moneda) {
        return categorias.stream()
                .map(c -> new FilaDeCategoria(c.nombre(), dinero(c.total(), moneda), porcentaje(c.porcentaje()),
                        entero(c.cantidad())))
                .toList();
    }

    private FilaDelDetalle fila(MovimientoDelResumen m, String monedaBase, ZoneId zona) {
        String tipo = m.tipo() == TipoDelResumen.INGRESO
                ? texto("reporte.resumen.tipo.ingreso")
                : texto("reporte.resumen.tipo.gasto");
        return new FilaDelDetalle(fechaDelDetalle.format(m.fecha().atZone(zona)), tipo, m.descripcion(), m.categoria(),
                m.cuenta(), dinero(m.montoBase(), monedaBase),
                monedaBase.equals(m.moneda()) ? "" : dinero(m.monto(), m.moneda()));
    }

    private String texto(String clave, Object... argumentos) {
        return textos.texto(clave, List.of(argumentos), idioma);
    }

    private String dinero(BigDecimal monto, String moneda) {
        NumberFormat numero = NumberFormat.getNumberInstance(formato);
        numero.setMaximumFractionDigits(MAX_DECIMALES);
        return numero.format(monto) + " " + moneda;
    }

    private String entero(long cantidad) {
        return NumberFormat.getIntegerInstance(formato).format(cantidad);
    }

    private String porcentaje(BigDecimal valor) {
        NumberFormat numero = NumberFormat.getNumberInstance(formato);
        numero.setMinimumFractionDigits(1);
        numero.setMaximumFractionDigits(1);
        return numero.format(valor) + "%";
    }
}
