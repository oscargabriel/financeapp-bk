package com.oscargabriel.financeapp.reportes.domain.model;

import java.util.List;

/**
 * Lo que dibuja la plantilla del resumen: cada rotulo y cada valor ya traducido y formateado como texto, en el idioma
 * del usuario (FIN-209, design.md, decision 3). aviso es el texto de un rango sin movimientos y va vacio en los demas;
 * con vacio las listas de filas vienen vacias. columnasDeCategoria y columnasDelDetalle son las filas de rotulos de
 * cada tabla.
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
        String movimientosRotulo,
        String movimientos,
        String aviso,
        boolean vacio,
        String tituloDeIngresos,
        String sinIngresos,
        String tituloDeGastos,
        String sinGastos,
        FilaDeCategoria columnasDeCategoria,
        List<FilaDeCategoria> categoriasDeIngreso,
        List<FilaDeCategoria> categoriasDeGasto,
        String tituloDelDetalle,
        FilaDelDetalle columnasDelDetalle,
        List<FilaDelDetalle> detalle) {

    public record FilaDeCategoria(String nombre, String total, String porcentaje, String movimientos) {
    }

    /** montoDeLaCuenta va vacio cuando la cuenta esta en la moneda base. */
    public record FilaDelDetalle(String fecha, String tipo, String descripcion, String categoria, String cuenta,
            String monto, String montoDeLaCuenta) {
    }
}
