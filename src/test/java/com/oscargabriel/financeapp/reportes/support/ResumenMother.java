package com.oscargabriel.financeapp.reportes.support;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import com.oscargabriel.financeapp.compartido.domain.model.DateFormat;
import com.oscargabriel.financeapp.compartido.domain.model.NumberFormat;
import com.oscargabriel.financeapp.reportes.domain.model.DatosDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.MovimientoDelResumen;
import com.oscargabriel.financeapp.reportes.domain.model.TipoDelResumen;

public final class ResumenMother {

    public static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    public static final LocalDate DESDE = LocalDate.of(2026, 10, 1);
    public static final LocalDate HASTA = LocalDate.of(2026, 10, 31);

    public static final UUID SALARIO_ID = UUID.fromString("40000000-0000-7000-8000-000000000002");
    public static final UUID FREELANCE_ID = UUID.fromString("40000000-0000-7000-8000-000000000004");
    public static final UUID MERCADO_ID = UUID.fromString("40000000-0000-7000-8000-000000000001");
    public static final UUID RESTAURANTES_ID = UUID.fromString("40000000-0000-7000-8000-000000000003");
    public static final UUID TRANSPORTE_ID = UUID.fromString("40000000-0000-7000-8000-000000000005");
    public static final UUID VIAJES_ID = UUID.fromString("40000000-0000-7000-8000-000000000006");

    private ResumenMother() {
    }

    public static DatosDelResumen datos(MovimientoDelResumen... movimientos) {
        return datosCon(DateFormat.DMY, NumberFormat.DOT_COMMA, movimientos);
    }

    public static DatosDelResumen datosCon(DateFormat fechas, NumberFormat numeros,
            MovimientoDelResumen... movimientos) {
        return new DatosDelResumen("COP", BOGOTA, fechas, numeros, List.of(movimientos));
    }

    public static MovimientoDelResumen ingreso(UUID categoriaId, String categoria, String montoBase, String instante) {
        return movimiento(TipoDelResumen.INGRESO, categoriaId, categoria, "Efectivo", montoBase, montoBase, "COP",
                instante);
    }

    public static MovimientoDelResumen gasto(UUID categoriaId, String categoria, String montoBase, String instante) {
        return movimiento(TipoDelResumen.GASTO, categoriaId, categoria, "Efectivo", montoBase, montoBase, "COP",
                instante);
    }

    /** 10 USD de una cuenta en dolares que valen 41.000 COP: monto y montoBase distintos a proposito. */
    public static MovimientoDelResumen gastoEnDolares(String instante) {
        return movimiento(TipoDelResumen.GASTO, VIAJES_ID, "Viajes", "Billetera USD", "41000.0000", "10.0000", "USD",
                instante);
    }

    public static MovimientoDelResumen movimiento(TipoDelResumen tipo, UUID categoriaId, String categoria,
            String cuenta, String montoBase, String monto, String moneda, String instante) {
        return new MovimientoDelResumen(Instant.parse(instante), tipo, tipo == TipoDelResumen.GASTO ? "Gasto" : "Ingreso",
                categoriaId, categoria, cuenta, new BigDecimal(montoBase), new BigDecimal(monto), moneda);
    }

    /**
     * Tres movimientos del mes: un salario, un mercado de 1.200.500,75 que a las 23:30 de Bogota ya es del dia
     * siguiente en UTC, y 10 USD de viajes.
     */
    public static DatosDelResumen datosDelMes() {
        return datosDelMes(DateFormat.DMY, NumberFormat.DOT_COMMA);
    }

    /** Los mismos tres movimientos de {@link #datosDelMes()} con los formatos del usuario que se pidan. */
    public static DatosDelResumen datosDelMes(DateFormat fechas, NumberFormat numeros) {
        return datosCon(fechas, numeros,
                ingreso(SALARIO_ID, "Salario", "5300000.0000", "2026-10-05T15:00:00Z"),
                gasto(MERCADO_ID, "Mercado", "1200500.7500", "2026-10-16T04:30:00Z"),
                gastoEnDolares("2026-10-20T15:00:00Z"));
    }
}
