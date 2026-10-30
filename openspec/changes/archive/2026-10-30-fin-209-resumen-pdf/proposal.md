# Proposal

Origen: FIN-209, del epic FIN-208 (Reportes en PDF).

## Why

Inicio muestra la gráfica del mes, pero el usuario no tiene cómo llevarse un resumen de ingresos y
gastos de un rango que él elija. Hoy ningún endpoint devuelve un binario y el back no genera PDF.
Esta tarea crea el endpoint del resumen general con sus totales, el resumen por categoría y el
detalle; la gráfica de líneas llega con FIN-210 y el botón del front con FIN-211.

## What Changes

- `GET /api/reports/summary/pdf?from=…&to=…`, con sesión: responde `application/pdf` con
  `Content-Disposition: attachment; filename="resumen-<from>-<to>.pdf"` (`summary-…` en inglés).
- El PDF abre con el rango, la moneda base, los totales de ingresos y de gastos, el neto y el número
  de movimientos; sigue un resumen por categoría en dos bloques (ingresos y gastos) con total,
  porcentaje dentro de su tipo y número de movimientos; y cierra con el detalle de ingresos y gastos
  del más reciente al más antiguo. Un rango sin ingresos ni gastos devuelve el PDF con un aviso.
- Textos, fechas y montos en el idioma del usuario (`es-CO` / `en-US`).
- Errores 400 `VALIDATION_ERROR` con las mismas reglas de `GET /api/reports/transactions` y 401 sin
  sesión, en JSON como el resto del API.
- Módulo nuevo `reportes` (paquete hermano de `telegram`), que llega al core por un puerto propio y
  un adapter en `puente/`. `ArquitecturaTest` lo aísla como a los demás.
- Dependencia nueva: JasperReports 7.1.0 (`jasperreports`, `jasperreports-pdf`,
  `jasperreports-fonts`).
- El movimiento del reporte del core gana el nombre de su cuenta (también de una cuenta borrada),
  que el detalle necesita. El JSON de `GET /api/reports/transactions` no cambia.
- El parseo de `from`/`to` del controller de reportes pasa a `compartido`, para que los dos
  endpoints apliquen la misma regla sin copiarla.

Decisiones del epic FIN-208 que el change aplica (todas del 29-10-2026):

- Cada PDF tiene su endpoint `GET /api/reports/<reporte>/pdf` y su plantilla en el módulo
  `reportes`; el resumen general es `summary`.
- El back genera los PDF con JasperReports en el módulo propio `reportes`, que llega al core por un
  puerto propio y un adapter en `puente/`.
- El resumen general cubre ingresos y gastos en el resumen por categoría y en el detalle, ordenado
  por fecha descendente.
- Sin tope de rango de fechas.
- Entran `INCOME` y `EXPENSE` con las reglas de `GET /api/reports/transactions`; transferencias y
  pagos de tarjeta no entran en ningún total, sección ni detalle. Montos en la moneda base con la
  tasa de la fecha de cada movimiento.
- Disponible en los dos planes: no consulta el plan.
- Textos, fechas y montos en el idioma del usuario (`es-CO`/`en-US`), como decidió FIN-187.

## Fuera de alcance

- La gráfica de líneas de ingresos y gastos: FIN-210.
- El botón y el diálogo de Inicio: FIN-211, en `financeapp-fr`.
- Filtrar el resumen por cuenta o categoría, y enviarlo por Telegram o por correo (fuera de alcance
  del epic).
- Otros PDF: entran como tareas nuevas del epic.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `reportes`: se agregan los requisitos del PDF de resumen general (contenido, aviso del rango
  vacío, idioma, nombre del archivo, validación y autenticación).

## Impact

- Código: módulo nuevo `com.oscargabriel.financeapp.reportes`; adapter nuevo en `puente/`;
  `ReportedTransaction` y `TransactionReportR2dbcAdapter` (nombre de la cuenta);
  `TransactionReportController` (parseo de fechas movido a `compartido`); `messages*.properties`
  (claves `reporte.resumen.*`); `ReglasDeArquitectura` y `TextosTraducidosTest`.
- Plantilla `src/main/resources/reportes/resumen-general.jrxml`.
- `build.gradle`: JasperReports 7.1.0.
- API: endpoint nuevo, documentado en `docs/api/reportes.md` y en su fila de `contrato-api.md`.
- Docs: tabla de módulos de `AGENTS.md` y *Módulos y puentes* de `docs/arquitectura.md`.
- `bruno/reports/` y `bruno-personal/`: requests del endpoint nuevo.
- Despliegue: la imagen distroless tiene que poder renderizar el PDF (ver design.md, riesgos).
