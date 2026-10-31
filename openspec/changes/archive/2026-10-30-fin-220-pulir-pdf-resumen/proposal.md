# Proposal

FIN-220, del epic FIN-208 (Reportes en PDF). Salió al renderizar a imagen el PDF de FIN-209 en su
verificación manual; se toma después de FIN-210, que agregó la gráfica a la misma plantilla.

## Why

El PDF del resumen general ya trae lo que tiene que traer, pero la maquetación de
`resumen-general.jrxml` lo hace difícil de leer: el título del detalle queda lejos de sus
encabezados, los encabezados tocan la primera fila, las filas de dos líneas se pegan a la siguiente y
la descripción casi toca la categoría. El aviso del rango vacío en inglés tampoco es gramatical.

## What Changes

Renderizado el PDF actual (`VistaMother.conFilasLargas`, después de FIN-210) se ve esto, que es la
base del change:

- **Encabezados de las tablas de categorías.** Ya salen en negrita: llevan `style="Negrita"` desde
  FIN-209. El criterio queda cubierto con un test que fija la fuente de esas celdas, sin tocar la
  plantilla.
- **Título del detalle y sus encabezados.** La banda `title` mide 538 pt y su último elemento termina
  en 516: quedan 22 pt vacíos, más los ~10 pt de la línea de arriba de los encabezados de una línea
  (alineados abajo en una banda de 26). La banda se ajusta para dejar 4 pt bajo el título del
  detalle, y los encabezados del detalle se reducen a dos líneas justas (20 pt), que son las que
  ocupa «Monto en la cuenta» / «Amount in account».
- **Encabezados pegados a la primera fila.** La banda `columnHeader` deja 4 pt bajo los encabezados.
- **Filas de dos líneas pegadas a la siguiente.** La banda del detalle deja 3 pt bajo sus elementos;
  Jasper conserva ese espacio cuando un campo se estira, así que también separa las filas de dos
  líneas.
- **Columnas del detalle.** Se redistribuyen los 515 pt con anchos medidos en DejaVu Sans de 8 pt:
  «Bancolombia Nómina» (85,3 pt) cabe en una línea en Cuenta (88 pt), y entre Descripción y Categoría
  quedan 10 pt en vez de 4. Fecha, Tipo, Categoría, Monto y Monto en la cuenta siguen cabiendo con
  sus textos más largos de FIN-209.
- **La gráfica y el bloque de ingresos.** La leyenda de la gráfica toca el título «Ingresos por
  categoría». Ese caso no está en los criterios de la tarea, pero cae dentro de su título («sin
  huecos ni filas pegadas»), en la misma plantilla: el bloque de categorías baja 8 pt.
- **Aviso del rango vacío en inglés.** `reporte.resumen.vacio` de `messages_en.properties` pasa a
  «There is no income or expense in the selected range.».

Decisiones del epic FIN-208 que el change respeta: textos, fechas y montos en el idioma del usuario
(29-10-2026), y la plantilla del resumen en el módulo `reportes` (29-10-2026). El change no cambia qué
datos trae el PDF ni el endpoint.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna. La spec `reportes` no fija la maquetación ni el texto del aviso: solo dice que el rango vacío
trae un aviso. El change lleva `skip_specs: true`.

## Impact

- `src/main/resources/reportes/resumen-general.jrxml`: alturas de las bandas `title`, `columnHeader` y
  `detail`, posición de los elementos bajo la gráfica y anchos de las columnas del detalle.
- `src/main/resources/messages_en.properties`: el texto de `reporte.resumen.vacio`.
- `ResumenJasperAdapter.llenar` pasa de `private` a visible en el paquete, como `plantilla()`: los
  tests nuevos miran las posiciones de los elementos del `JasperPrint`, porque el texto extraído del
  PDF no dice si dos filas se pegan.
- Tests: `ResumenJasperAdapterTest`, `TextosDelResumenTest` y `VistaMother`.
- Sin cambios de API, de base de datos ni de `bruno/`.

## Fuera de alcance

- Cambiar qué datos trae el PDF, su orden o sus formatos.
- La forma de la gráfica (FIN-210).
- Filtrar el resumen por cuenta o categoría, y enviarlo por Telegram o por correo (fuera de alcance
  del epic, 29-10-2026).
