package com.oscargabriel.financeapp.reportes.application.usecase;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.reportes.domain.model.AgrupacionDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.CategoriaDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.MovimientoDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.ResumenGeneral;
import com.oscargabriel.financeapp.reportes.domain.model.SerieDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.TipoDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDeCategoria;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDelDetalle;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.Grafica;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.PuntoDeLaGrafica;

/**
 * Los textos del PDF del resumen general (FIN-209, design.md, decision 3): los rotulos de las claves
 * reporte.resumen.* en el idioma que se pide, y las fechas, montos y porcentajes en los formatos de fecha y de numeros
 * del usuario (FIN-237), de modo que la plantilla solo dibuja cadenas. El idioma solo decide el mes de {@code dmy-text}
 * y los rotulos de mes de la grafica (es-CO o en-US).
 * <p>
 * Una instancia por resumen: los {@code DecimalFormat} se crean una vez en el constructor (FIN-221) y no son seguros
 * entre hilos, asi que no se comparte entre peticiones ({@code ReportePdfUseCase.resumen} la crea en cada llamada).
 */
final class TextosDelResumen {

    private static final Locale COLOMBIA = Locale.forLanguageTag("es-CO");

    private final TextoTraducidoPort textos;
    private final Locale idioma;
    private final DateFormat fechas;
    private final NumberFormat numeros;
    private final DecimalFormat montos;
    private final DecimalFormat enteros;
    private final DecimalFormat porcentajes;
    private final DateTimeFormatter rotuloDelMes;
    private final DateTimeFormatter rotuloDelDiaDelAnio;
    private final DateTimeFormatter rotuloDelDiaDeVariosAnios;

    TextosDelResumen(TextoTraducidoPort textos, Locale idioma, DateFormat fechas, NumberFormat numeros) {
        this.textos = textos;
        this.idioma = idioma;
        this.fechas = fechas;
        this.numeros = numeros;
        this.montos = numeros.decimalFormat("#,##0.##");
        this.enteros = numeros.decimalFormat("#,##0");
        this.porcentajes = numeros.decimalFormat("#,##0.0");
        this.rotuloDelMes = DateTimeFormatter.ofPattern("MMM yyyy",
                "en".equals(idioma.getLanguage()) ? Locale.US : COLOMBIA);
        String diaYMes = fechas == DateFormat.MDY ? "MM/dd" : "dd/MM";
        this.rotuloDelDiaDelAnio = DateTimeFormatter.ofPattern(diaYMes);
        this.rotuloDelDiaDeVariosAnios = DateTimeFormatter.ofPattern(diaYMes + "/yy");
    }

    VistaDelResumen vista(ResumenGeneral resumen) {
        return new VistaDelResumen(
                texto("reporte.resumen.titulo"),
                texto("reporte.resumen.rango"),
                fechas.format(resumen.desde(), idioma) + " – " + fechas.format(resumen.hasta(), idioma),
                texto("reporte.resumen.moneda"),
                resumen.moneda(),
                texto("reporte.resumen.ingresos"),
                dinero(resumen.ingresos(), resumen.moneda()),
                texto("reporte.resumen.gastos"),
                dinero(resumen.gastos(), resumen.moneda()),
                texto("reporte.resumen.neto"),
                dinero(resumen.neto(), resumen.moneda()),
                resumen.neto().signum() < 0,
                texto("reporte.resumen.movimientos"),
                entero(resumen.cantidad()),
                resumen.vacio() ? texto("reporte.resumen.vacio") : "",
                resumen.vacio(),
                grafica(resumen),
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
                        texto("reporte.resumen.columna.monto-cuenta"), false),
                resumen.movimientos().stream().map(m -> fila(m, resumen.moneda(), resumen.zona())).toList(),
                texto("reporte.resumen.pagina"));
    }

    String archivo(LocalDate desde, LocalDate hasta) {
        return texto("reporte.resumen.archivo", desde.toString(), hasta.toString());
    }

    private Grafica grafica(ResumenGeneral resumen) {
        SerieDelResumen serie = resumen.serie();
        DateTimeFormatter rotulo = rotuloDelPeriodo(serie.agrupacion(), resumen.desde(), resumen.hasta());
        String eje = switch (serie.agrupacion()) {
            case DIA -> "reporte.resumen.eje.dia";
            case SEMANA -> "reporte.resumen.eje.semana";
            case MES -> "reporte.resumen.eje.mes";
        };
        return new Grafica(texto("reporte.resumen.grafica"), texto(eje), resumen.moneda(),
                texto("reporte.resumen.ingresos"), texto("reporte.resumen.gastos"), numeros,
                serie.periodos().stream()
                        .map(p -> new PuntoDeLaGrafica(rotulo.format(p.inicio()), p.ingresos(), p.gastos()))
                        .toList());
    }

    private DateTimeFormatter rotuloDelPeriodo(AgrupacionDelResumen agrupacion, LocalDate desde, LocalDate hasta) {
        if (agrupacion == AgrupacionDelResumen.MES) {
            return rotuloDelMes;
        }
        return desde.getYear() == hasta.getYear() ? rotuloDelDiaDelAnio : rotuloDelDiaDeVariosAnios;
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
        return new FilaDelDetalle(fechas.format(m.fecha().atZone(zona).toLocalDate(), idioma), tipo, m.descripcion(),
                m.categoria(), m.cuenta(), dinero(m.montoBase(), monedaBase),
                monedaBase.equals(m.moneda()) ? "" : dinero(m.monto(), m.moneda()), m.tipo() == TipoDelResumen.INGRESO);
    }

    private String texto(String clave, Object... argumentos) {
        return textos.texto(clave, List.of(argumentos), idioma);
    }

    private String dinero(BigDecimal monto, String moneda) {
        return montos.format(monto) + " " + moneda;
    }

    private String entero(long cantidad) {
        return enteros.format(cantidad);
    }

    private String porcentaje(BigDecimal valor) {
        return porcentajes.format(valor) + "%";
    }
}
