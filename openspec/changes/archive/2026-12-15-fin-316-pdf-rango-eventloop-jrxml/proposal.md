# Proposal

Origen: **FIN-316** (`[BK] GET /api/reports/summary/pdf acota fechas al rango absoluto, sale del event loop y precompila JRXML`), parte del epic **FIN-208** (*Reportes en PDF*).

## Why

`GET /api/reports/summary/pdf` solo valida hoy que `from` no sea posterior a `to`, lo que permite pedir rangos extremos de miles de años y disparar consultas y renderizados costosos. Además, `ReportePdfUseCase` construye `ResumenGeneral.de()` y `TextosDelResumen.vista()` en el hilo I/O antes de cambiar a `boundedElastic()`, y `ResumenJasperAdapter` compila las plantillas `.jrxml` en la primera petición bajo `synchronized`, penalizando el arranque en frío y la concurrencia.

## What Changes

- Acotar `from` y `to` en `GET /api/reports/summary/pdf` al rango absoluto `from >= 2000-01-01` y `to <= hoy + 1 año` (en la zona horaria del usuario), respondiendo `400` `VALIDATION_ERROR` en JSON en el campo `from` o `to` con mensajes i18n en español e inglés, sin consultar movimientos ni generar el PDF, y manteniendo sin tope el ancho dentro de esos límites.
- Ejecutar `ResumenGeneral.de()`, `TextosDelResumen.vista()` y el renderizado Jasper juntos dentro de un único `Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())` en `ReportePdfUseCase`.
- Precompilar `resumen-general.jrxml` y `resumen-categorias.jrxml` a `.jasper` en el build de Gradle y cargarlos al arranque en `ResumenJasperAdapter` sin `synchronized` ni compilación en runtime, moviendo `jasperreports-jdt` fuera del classpath de ejecución.
- Actualizar el contrato en `docs/api/reportes.md` y `docs/api/contrato-api.md`, los mensajes en `messages.properties` y `messages_en.properties`, y la colección `bruno/reports/`.

### Decisiones del epic FIN-208 que aplica

- Se mantiene sin tope de ancho el resumen general, pero `from` y `to` en `GET /api/reports/summary/pdf` se acotan al rango absoluto `>= 2000-01-01` y `<= hoy + 1 año` (400 `VALIDATION_ERROR` fuera de rango), sin límite de filas ni rate limit adicional (15-12-2026).
- El resumen general no tiene tope de rango de fechas (29-10-2026).
- Cada PDF tiene su endpoint `GET /api/reports/<reporte>/pdf` y su plantilla en el módulo `reportes`; el resumen general es `summary` (29-10-2026).
- El back genera los PDF con JasperReports en el módulo `reportes`, llegando al core por un puerto propio y un adapter en `puente/` (29-10-2026).
- Textos, fechas y montos del resumen general en el idioma del usuario (`es-CO`/`en-US`) (29-10-2026).

### Fuera de alcance

- Filtrar el resumen general por cuenta o categoría. Fuera de alcance del epic FIN-208.
- Enviar el resumen general por Telegram o por correo. Fuera de alcance del epic FIN-208.
- Limitar los selectores de fecha en el frontend al rango absoluto del API y sincronizar el contrato. FIN-331.
- Tope de ancho de rango, límite de filas o rate limit adicional en `GET /api/reports/summary/pdf`. Descartado al proponer: la decisión del 15-12-2026 del epic FIN-208 excluye explícitamente estos límites.

## Capabilities

### New Capabilities

### Modified Capabilities
- `reportes`: se extiende `Validación de los parámetros del resumen general` para rechazar `from < 2000-01-01` y `to > hoy + 1 año` (en la zona horaria del usuario) con 400 `VALIDATION_ERROR` en el campo correspondiente.

## Impact

- Código: `reportes` (`ReportePdfUseCase`, `DatosDelResumenPort`, `PreferenciasDelResumen`, `MovimientosDelResumen`, `GeneradorDePdfPort`, `ResumenJasperAdapter`), `puente` (`DatosDelResumenAdapter`), `src/main/resources/messages.properties` y `messages_en.properties`.
- Build: `build.gradle` (tarea de precompilación JRXML → `.jasper` enganchada a `processResources` y reubicación de `jasperreports-jdt` a configuración de compilación de plantillas).
- Contrato y pruebas: `docs/api/reportes.md`, `docs/api/contrato-api.md`, `bruno/reports/` y tests unitarios de `reportes` y `puente`.
