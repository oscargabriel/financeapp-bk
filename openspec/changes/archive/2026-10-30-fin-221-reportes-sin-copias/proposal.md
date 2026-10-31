# Proposal

FIN-221, del epic FIN-208 (Reportes en PDF). Salió de la revisión de código de FIN-209 como hallazgos
de mantenimiento sin fallo visible; se toma después de FIN-210 y FIN-220, que tocaron la misma
plantilla.

## Why

El módulo `reportes` copia a mano lo que debería estar una sola vez: las tablas de ingresos y de
gastos por categoría son dos bloques idénticos de `resumen-general.jrxml`, y los parámetros de la
plantilla se escriben tres veces (record, mapa del adapter y jrxml) sin que nada avise si uno falta:
el parámetro llega en null y el PDF sale con un hueco. FIN-224 va a volver a tocar la plantilla, y
conviene que lo haga sobre una sola tabla y con la red del test.

## What Changes

- **Una sola tabla de categorías.** Sale de `resumen-general.jrxml` a un subreport nuevo,
  `reportes/resumen-categorias.jrxml`, que recorre los dos bloques (ingresos y gastos) y dibuja por
  cada uno su título y la tabla. La plantilla principal lo usa una vez y le pasa los cuatro rótulos
  de columna una sola vez. El adapter compila las dos plantillas en la primera petición y las guarda.
- **Parámetros comprobados por test.** `ResumenJasperAdapterTest` compara los parámetros que declara
  cada plantilla con los que recibe: el mapa del adapter contra `resumen-general.jrxml`, lo que la
  plantilla principal le pasa al subreport contra `resumen-categorias.jrxml`, y lo que la tabla le
  pasa a su dataset contra el dataset. Falta uno o sobra uno, y el test falla con su nombre.
- **Formatos una vez por resumen.** `TextosDelResumen` crea sus tres `NumberFormat` (montos, enteros y
  porcentajes) en el constructor, no en cada celda. `ReportePdfUseCase` ya crea una instancia por
  petición, así que no se comparten entre hilos.
- **El PDF no cambia.** Ni textos, ni posiciones, ni fuentes, en `es` y en `en`: se comprueba
  comparando las posiciones de cada texto antes y después del cambio, y con el probador leyendo el PDF
  como imagen. La única diferencia posible está en un resumen de varias páginas: el título de gastos ya
  no puede quedar solo al pie de una página, pasa a la siguiente con su tabla (`design.md`, riesgos).

`VistaDelResumen` no cambia: sus campos ya dicen todo lo que la plantilla necesita, y el adapter arma
los dos bloques con ellos.

Decisiones del epic FIN-208 que el change respeta: el módulo propio `reportes` con JasperReports
(29-10-2026) y los textos en el idioma del usuario (29-10-2026); no toca ninguna otra.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: es un refactor sin cambio de comportamiento, con `skip_specs: true`.

## Impact

- `src/main/resources/reportes/resumen-general.jrxml` (pierde las dos tablas y seis parámetros, gana
  el subreport) y `src/main/resources/reportes/resumen-categorias.jrxml` (nuevo).
- `reportes/infrastructure/adapter/out/pdf/ResumenJasperAdapter` y su test.
- `reportes/application/usecase/TextosDelResumen`.
- Sin cambios en el API, en `bruno/` ni en `bruno-personal/`. El `.dockerignore` ya deja pasar
  `src/`, así que la plantilla nueva entra en la imagen; la imagen se comprueba en FIN-222.

## Fuera de alcance

- Mover el título del detalle para que no quede solo al pie de una página: es FIN-224, que espera
  este change.
- Comprobar por test los nombres de los campos de los data sources (las claves de los mapas de
  filas contra los `<field>` de la plantilla): el criterio de FIN-221 habla de parámetros, y los
  campos ya los cubren los tests de maquetación, que fallan si una columna sale vacía.
- Construir el mapa de parámetros por reflexión sobre `VistaDelResumen` (ver `design.md`).
