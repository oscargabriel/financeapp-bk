package com.oscargabriel.financeapp.reportes.domain.model;

import java.math.BigDecimal;
import java.util.List;

import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;

/**
 * Lo que dibuja la plantilla del resumen: cada rotulo y cada valor ya traducido y formateado como texto, en el idioma
 * del usuario (FIN-209, design.md, decision 3). aviso es el texto de un rango sin movimientos y va vacio en los demas;
 * con vacio las listas de filas vienen vacias. columnasDeCategoria y columnasDelDetalle son las filas de rotulos de
 * cada tabla. netoNegativo lo usa la plantilla para elegir el color del neto (FIN-225); piePagina es el patron del pie
 * («Pagina {0} de {1}»), sin formatear: el total de paginas solo lo conoce Jasper al terminar de llenar.
 */
public record VistaDelResumen(
        String titulo,
        String rangoRotulo,
        String rango,
        String monedaRotulo,
        String moneda,
        String ingresosRotulo,
        String ingresos,
        String gastosRotulo,
        String gastos,
        String netoRotulo,
        String neto,
        boolean netoNegativo,
        String movimientosRotulo,
        String movimientos,
        String aviso,
        boolean vacio,
        Grafica grafica,
        String tituloDeIngresos,
        String sinIngresos,
        String tituloDeGastos,
        String sinGastos,
        FilaDeCategoria columnasDeCategoria,
        List<FilaDeCategoria> categoriasDeIngreso,
        List<FilaDeCategoria> categoriasDeGasto,
        String tituloDelDetalle,
        FilaDelDetalle columnasDelDetalle,
        List<FilaDelDetalle> detalle,
        String piePagina) {

    /**
     * La grafica de ingresos y gastos (FIN-210, design.md, decision 2). Es la unica parte de la vista con numeros sin
     * formatear: la libreria elige los del eje Y segun el rango de los datos, asi que los escribe con el formato de
     * numeros del usuario (FIN-237).
     */
    public record Grafica(String titulo, String ejeX, String ejeY, String serieDeIngresos, String serieDeGastos,
            NumberFormat formatoDeMontos, List<PuntoDeLaGrafica> puntos) {
    }

    public record PuntoDeLaGrafica(String rotulo, BigDecimal ingresos, BigDecimal gastos) {
    }

    public record FilaDeCategoria(String nombre, String total, String porcentaje, String movimientos) {
    }

    /**
     * montoDeLaCuenta va vacio cuando la cuenta esta en la moneda base. ingreso lo usa la plantilla para elegir el
     * color del monto (FIN-225); es false en la fila de rotulos.
     */
    public record FilaDelDetalle(String fecha, String tipo, String descripcion, String categoria, String cuenta,
            String monto, String montoDeLaCuenta, boolean ingreso) {
    }
}
