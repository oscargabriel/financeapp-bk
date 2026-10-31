# Proposal

Origen: FIN-210, del epic FIN-208 (*Reportes en PDF*).

## Why

FIN-209 entregó el PDF del resumen general sin gráfica: el usuario ve los totales y el detalle del
rango, pero no cómo se repartieron en el tiempo. Inicio lo muestra con una gráfica de barras de Chart.js
en el front; en el PDF hay que dibujarla en el servidor, y con cualquier rango, porque el resumen no
tiene tope.

## What Changes

- El PDF del resumen general gana, entre el encabezado y el resumen por categoría, una gráfica de
  líneas con dos series, ingresos y gastos, en la moneda base y sumadas con las mismas reglas del
  resumen (mismos movimientos, mismo `montoBase`).
- Un punto por día si el rango es de hasta 62 días, por semana (de lunes a domingo) hasta un año y
  por mes si es mayor. Los periodos sin movimientos valen cero; los de los bordes cuentan solo los
  días dentro del rango.
- El eje X rotula uno de cada n puntos para que las fechas no se pisen con ningún rango. El eje Y, la
  leyenda y los rótulos siguen el idioma y el formato de montos del usuario.
- Un rango de un día o sin movimientos también dibuja la gráfica (un punto, o todo en cero).
- Nueva dependencia `org.jfree:jfreechart` para dibujar la gráfica.
- La imagen de `deployment/Dockerfile` se comprueba construyéndola y descargando el PDF: la gráfica
  se dibuja con AWT y la suite local no prueba la distroless.
- `docs/api/reportes.md` describe la gráfica en el contenido del PDF. El contrato (ruta, parámetros,
  respuesta) no cambia.

Decisiones del epic FIN-208 que aplica:

- La gráfica del resumen general es de líneas, ingresos y gastos, en vez de barras: así escala con
  cualquier rango (29-10-2026).
- El resumen general no tiene tope de rango de fechas (29-10-2026).
- En el resumen general entran `INCOME` y `EXPENSE` con las reglas de `GET /api/reports/transactions`;
  montos en la moneda base con la tasa de la fecha de cada movimiento (29-10-2026).
- Textos, fechas y montos del resumen general en el idioma del usuario (`es-CO`/`en-US`) (29-10-2026).
- El back genera los PDF con JasperReports en el módulo `reportes` (29-10-2026).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `reportes`: el PDF del resumen general suma la gráfica de ingresos y gastos por periodo, y el rango
  sin movimientos la dibuja en cero junto al aviso.

## Fuera de alcance

- Filtrar el resumen general por cuenta o categoría, y enviarlo por Telegram o por correo (fuera de
  alcance del epic).
- Cambiar la gráfica de barras de Inicio o su forma de agrupar: es del front.
- Pulir el resto de la plantilla (FIN-220) y dejar de copiar a mano sus parámetros (FIN-221).
- Elegir la agrupación (día, semana, mes) desde el request: la decide el largo del rango.

## Impact

- `reportes/domain/model`: la serie por periodo del resumen y su agrupación.
- `reportes/application/usecase/TextosDelResumen` y `VistaDelResumen`: rótulos de la gráfica.
- `reportes/infrastructure/adapter/out/pdf`: la gráfica con JFreeChart y su paso a Jasper.
- `src/main/resources/reportes/resumen-general.jrxml`, `messages.properties`, `messages_en.properties`.
- `build.gradle`: `org.jfree:jfreechart` 1.5.6.
- `bruno/reports/`: rangos de un día, de semanas y de meses.
- `docs/api/reportes.md`.
- Sin cambios de base de datos ni del JSON de ningún endpoint.
