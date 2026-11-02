package com.oscargabriel.financeapp.reportes.support;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDeCategoria;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.FilaDelDetalle;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.Grafica;
import com.oscargabriel.financeapp.reportes.domain.model.VistaDelResumen.PuntoDeLaGrafica;

public final class VistaMother {

    private VistaMother() {
    }

    /** Una vista en espanol, con tildes y enie, con filas en los dos bloques y en el detalle. */
    public static VistaDelResumen conMovimientos() {
        return new VistaDelResumen(
                "Resumen de movimientos",
                "Período",
                "1 de octubre de 2026 – 31 de octubre de 2026",
                "Moneda",
                "COP",
                "Ingresos",
                "5.300.000 COP",
                "Gastos",
                "1.241.500,75 COP",
                "Neto",
                "4.058.499,25 COP",
                false,
                "Movimientos",
                "3",
                "",
                false,
                grafica(false),
                "Ingresos por categoría",
                "Sin ingresos en el período",
                "Gastos por categoría",
                "Sin gastos en el período",
                new FilaDeCategoria("Categoría", "Total", "%", "Movimientos"),
                List.of(new FilaDeCategoria("Salario", "5.300.000 COP", "100,0%", "1")),
                List.of(new FilaDeCategoria("Mercado", "1.200.500,75 COP", "96,7%", "1"),
                        new FilaDeCategoria("Viajes", "41.000 COP", "3,3%", "1")),
                "Detalle de movimientos",
                new FilaDelDetalle("Fecha", "Tipo", "Descripción", "Categoría", "Cuenta", "Monto", "Monto en la cuenta",
                        false),
                List.of(new FilaDelDetalle("20/10/2026", "Gasto", "Pasajes a Cartagena", "Viajes", "Billetera USD",
                                "41.000 COP", "10 USD", false),
                        new FilaDelDetalle("15/10/2026", "Gasto", "Mercado semanal", "Mercado", "Efectivo",
                                "1.200.500,75 COP", "", false),
                        new FilaDelDetalle("05/10/2026", "Ingreso", "Salario de octubre", "Salario", "Efectivo",
                                "5.300.000 COP", "", true)),
                "Página {0} de {1}");
    }

    /** {@link #conMovimientos()} con un neto de -620.000 COP: la plantilla lo pinta como un gasto. */
    public static VistaDelResumen conNetoNegativo() {
        VistaDelResumen v = conMovimientos();
        return new VistaDelResumen(v.titulo(), v.rangoRotulo(), v.rango(), v.monedaRotulo(), v.moneda(),
                v.ingresosRotulo(), v.ingresos(), v.gastosRotulo(), v.gastos(), v.netoRotulo(), "-620.000 COP", true,
                v.movimientosRotulo(), v.movimientos(), "", false, v.grafica(), v.tituloDeIngresos(), v.sinIngresos(),
                v.tituloDeGastos(), v.sinGastos(), v.columnasDeCategoria(), v.categoriasDeIngreso(),
                v.categoriasDeGasto(), v.tituloDelDetalle(), v.columnasDelDetalle(), v.detalle(), v.piePagina());
    }

    /**
     * El detalle con los textos mas anchos que vio la verificacion manual (FIN-209, 7.2): la fecha con el tipo, la
     * categoria larga, las cuentas de nombre largo y montos en la moneda base y en otra; y FIN-220: una descripcion que
     * ocupa dos lineas y una cuenta de nombre largo junto a una descripcion que llega hasta la categoria.
     */
    public static VistaDelResumen conFilasLargas(boolean ingles) {
        VistaDelResumen v = conMovimientos();
        FilaDelDetalle columnas = ingles
                ? new FilaDelDetalle("Date", "Type", "Description", "Category", "Account", "Amount",
                        "Amount in account", false)
                : v.columnasDelDetalle();
        String gasto = ingles ? "Expense" : "Gasto";
        String ingreso = ingles ? "Income" : "Ingreso";
        return new VistaDelResumen(v.titulo(), v.rangoRotulo(), v.rango(), v.monedaRotulo(), v.moneda(),
                v.ingresosRotulo(), v.ingresos(), v.gastosRotulo(), v.gastos(), v.netoRotulo(), v.neto(),
                v.netoNegativo(), v.movimientosRotulo(), "3", "", false, v.grafica(), v.tituloDeIngresos(),
                v.sinIngresos(), v.tituloDeGastos(),
                v.sinGastos(), v.columnasDeCategoria(), v.categoriasDeIngreso(), v.categoriasDeGasto(),
                v.tituloDelDetalle(), columnas,
                List.of(new FilaDelDetalle("27/10/2026", gasto, "Cena de cumpleaños", "Restaurantes",
                                "Mastercard Oro", "-1.241.500,75 COP", "", false),
                        new FilaDelDetalle("26/10/2026", gasto, "Cine con amigos", "Entretenimiento",
                                "Cuenta en dólares", "-41.000 COP", "-10 USD", false),
                        new FilaDelDetalle("25/10/2026", ingreso, "Salario de octubre", "Salario", "Efectivo",
                                "5.300.000 COP", "", true),
                        new FilaDelDetalle("24/10/2026", gasto, "Mercado para el paseo", "Mercado",
                                "Bancolombia Nómina", "-350.000 COP", "", false),
                        new FilaDelDetalle("23/10/2026", gasto, "Regalo de cumpleaños para la abuela", "Regalos",
                                "Efectivo", "-120.000 COP", "", false)),
                ingles ? "Page {0} of {1}" : v.piePagina());
    }

    /** El detalle con las fechas mas anchas de {@code dmy-text} (FIN-237): {@code 28/sept/2026}, {@code 28/may/2026} y {@code 28/Mar/2026}. */
    public static VistaDelResumen conFechasAnchas() {
        VistaDelResumen v = conMovimientos();
        return new VistaDelResumen(v.titulo(), v.rangoRotulo(), v.rango(), v.monedaRotulo(), v.moneda(),
                v.ingresosRotulo(), v.ingresos(), v.gastosRotulo(), v.gastos(), v.netoRotulo(), v.neto(),
                v.netoNegativo(), v.movimientosRotulo(), "3", "", false, v.grafica(), v.tituloDeIngresos(),
                v.sinIngresos(), v.tituloDeGastos(), v.sinGastos(), v.columnasDeCategoria(), v.categoriasDeIngreso(),
                v.categoriasDeGasto(), v.tituloDelDetalle(), v.columnasDelDetalle(),
                List.of(new FilaDelDetalle("28/sept/2026", "Gasto", "Cena de cumpleaños", "Restaurantes",
                                "Mastercard Oro", "-1.241.500,75 COP", "", false),
                        new FilaDelDetalle("28/may/2026", "Gasto", "Cine con amigos", "Entretenimiento",
                                "Efectivo", "-41.000 COP", "", false),
                        new FilaDelDetalle("28/Mar/2026", "Ingreso", "Salario de octubre", "Salario", "Efectivo",
                                "5.300.000 COP", "", true)),
                v.piePagina());
    }

    /** Muchas categorias por tipo: los dos bloques juntos pasan de una pagina y el detalle sigue despues. */
    public static VistaDelResumen conMuchasCategorias(int porTipo) {
        VistaDelResumen v = conMovimientos();
        List<FilaDeCategoria> ingresos = new ArrayList<>();
        List<FilaDeCategoria> gastos = new ArrayList<>();
        for (int i = 1; i <= porTipo; i++) {
            ingresos.add(new FilaDeCategoria("Ingreso %03d".formatted(i), "1.000 COP", "1,0%", "1"));
            gastos.add(new FilaDeCategoria("Gasto %03d".formatted(i), "2.000 COP", "1,0%", "1"));
        }
        return new VistaDelResumen(v.titulo(), v.rangoRotulo(), v.rango(), v.monedaRotulo(), v.moneda(),
                v.ingresosRotulo(), v.ingresos(), v.gastosRotulo(), v.gastos(), v.netoRotulo(), v.neto(),
                v.netoNegativo(), v.movimientosRotulo(), v.movimientos(), "", false, v.grafica(), v.tituloDeIngresos(),
                v.sinIngresos(), v.tituloDeGastos(), v.sinGastos(), v.columnasDeCategoria(), ingresos, gastos,
                v.tituloDelDetalle(), v.columnasDelDetalle(), v.detalle(), v.piePagina());
    }

    /** El detalle de {@link #conMovimientos()} repetido {@code veces} veces: ocupa varias paginas. */
    public static VistaDelResumen conDetalleLargo(int veces) {
        VistaDelResumen v = conMovimientos();
        List<FilaDelDetalle> detalle = new ArrayList<>();
        for (int i = 0; i < veces; i++) {
            detalle.addAll(v.detalle());
        }
        return new VistaDelResumen(v.titulo(), v.rangoRotulo(), v.rango(), v.monedaRotulo(), v.moneda(),
                v.ingresosRotulo(), v.ingresos(), v.gastosRotulo(), v.gastos(), v.netoRotulo(), v.neto(),
                v.netoNegativo(), v.movimientosRotulo(), v.movimientos(), "", false, v.grafica(), v.tituloDeIngresos(),
                v.sinIngresos(), v.tituloDeGastos(), v.sinGastos(), v.columnasDeCategoria(), v.categoriasDeIngreso(),
                v.categoriasDeGasto(), v.tituloDelDetalle(), v.columnasDelDetalle(), detalle, v.piePagina());
    }

    /** Solo gastos: el bloque de ingresos trae su linea de "sin ingresos" y el resto sigue igual. */
    public static VistaDelResumen sinIngresos() {
        VistaDelResumen v = conMovimientos();
        return new VistaDelResumen(v.titulo(), v.rangoRotulo(), v.rango(), v.monedaRotulo(), v.moneda(),
                v.ingresosRotulo(), "0 COP", v.gastosRotulo(), v.gastos(), v.netoRotulo(), "-1.241.500,75 COP",
                true, v.movimientosRotulo(), "2", "", false, v.grafica(), v.tituloDeIngresos(), v.sinIngresos(),
                v.tituloDeGastos(), v.sinGastos(), v.columnasDeCategoria(), List.of(), v.categoriasDeGasto(),
                v.tituloDelDetalle(), v.columnasDelDetalle(), v.detalle().subList(0, 2), v.piePagina());
    }

    /** Un rango sin movimientos: el aviso, ninguna fila y los bloques de categorias vacios. */
    public static VistaDelResumen vacia() {
        VistaDelResumen v = conMovimientos();
        return new VistaDelResumen(v.titulo(), v.rangoRotulo(), v.rango(), v.monedaRotulo(), v.moneda(),
                v.ingresosRotulo(), "0 COP", v.gastosRotulo(), "0 COP", v.netoRotulo(), "0 COP",
                false, v.movimientosRotulo(), "0", "No hay movimientos en el período seleccionado.", true,
                grafica(true), v.tituloDeIngresos(), v.sinIngresos(), v.tituloDeGastos(), v.sinGastos(),
                v.columnasDeCategoria(), List.of(), List.of(), v.tituloDelDetalle(), v.columnasDelDetalle(), List.of(),
                v.piePagina());
    }

    /** La vista con movimientos y una grafica de {@code puntos} dias, en espanol o en ingles. */
    public static VistaDelResumen conGrafica(int puntos, boolean ingles) {
        VistaDelResumen v = conMovimientos();
        List<PuntoDeLaGrafica> serie = new ArrayList<>();
        for (int i = 0; i < puntos; i++) {
            serie.add(new PuntoDeLaGrafica(
                    ingles ? "10/%02d".formatted(i % 28 + 1) : "%02d/10".formatted(i % 28 + 1),
                    BigDecimal.valueOf(1_000_000L * (i % 4)), BigDecimal.valueOf(250_000L * (i % 7))));
        }
        Grafica grafica = ingles
                ? new Grafica("Income and expenses over the period", "Day", "COP", "Income", "Expenses",
                        NumberFormat.COMMA_DOT, serie)
                : new Grafica("Ingresos y gastos en el período", "Día", "COP", "Ingresos", "Gastos",
                        NumberFormat.DOT_COMMA, serie);
        return new VistaDelResumen(v.titulo(), v.rangoRotulo(), v.rango(), v.monedaRotulo(), v.moneda(),
                v.ingresosRotulo(), v.ingresos(), v.gastosRotulo(), v.gastos(), v.netoRotulo(), v.neto(),
                v.netoNegativo(), v.movimientosRotulo(), v.movimientos(), "", false, grafica, v.tituloDeIngresos(),
                v.sinIngresos(), v.tituloDeGastos(), v.sinGastos(), v.columnasDeCategoria(), v.categoriasDeIngreso(),
                v.categoriasDeGasto(), v.tituloDelDetalle(), v.columnasDelDetalle(), v.detalle(),
                ingles ? "Page {0} of {1}" : v.piePagina());
    }

    /** Cinco dias en espanol; con {@code enCero} todos sus montos valen cero. */
    private static Grafica grafica(boolean enCero) {
        List<PuntoDeLaGrafica> puntos = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            puntos.add(new PuntoDeLaGrafica("%02d/10".formatted(i + 1),
                    enCero ? BigDecimal.ZERO : BigDecimal.valueOf(1_000_000L * i),
                    enCero ? BigDecimal.ZERO : BigDecimal.valueOf(250_000L * (i + 1))));
        }
        return new Grafica("Ingresos y gastos en el período", "Día", "COP", "Ingresos", "Gastos",
                NumberFormat.DOT_COMMA, puntos);
    }
}
