# Design

## Context

Hoy la banda `title` de `resumen-general.jrxml` (alto 528) dibuja, bajo la gráfica y con
`positionType="Float"` y `printWhenExpression` `!$P{vacio}`: el título de ingresos en `y=386`, su
tabla en `y=404` (alto 30), el título de gastos en `y=444`, su tabla en `y=462` y el título del
detalle en `y=508`. Con `Float`, cada elemento conserva la distancia al de arriba aunque la tabla se
estire: 10 pt entre una tabla de ingresos y el título de gastos, 2 pt entre cada título y su tabla, y
16 pt entre la tabla de gastos y el título del detalle. Las dos tablas son el mismo `component
kind="table"` sobre el dataset `categorias`, copiado con otro data source y otro `sinFilas`.

`ResumenJasperAdapter.parametros()` llena un `HashMap` con 36 claves escritas a mano.

## Goals / Non-Goals

**Goals:** la tabla de categorías escrita una vez; un test que falle si un parámetro declarado no
llega o si llega uno no declarado; formatos numéricos creados una vez por resumen; el mismo PDF.

**Non-Goals:** cambiar la maquetación (FIN-224 la toca después), cambiar `VistaDelResumen` o el API.

## Decisions

### 1. Un subreport que recorre los dos bloques

`reportes/resumen-categorias.jrxml` (ancho 515, márgenes 0, sin `title` ni `pageHeader`) tiene por
data source los dos bloques, en orden ingresos y gastos, con los campos `titulo`, `sinFilas` y
`filas` (`JRDataSource`). Su banda `detail` (alto 58) lleva el título en `y=0` (alto 16, `Negrita`,
11 pt) y en `y=18` la tabla actual, tal cual (alto 30, `Float`), sobre el dataset `categorias`, con
`$F{filas}` como data source y `$F{sinFilas}` como `sinFilas`; la banda deja 10 pt bajo la tabla. Los
rótulos de columna llegan como parámetros del subreport y la tabla se los pasa a su dataset.

En `resumen-general.jrxml` los cuatro elementos de categorías se reemplazan por un
`element kind="subreport"` en `y=386`, alto 116 (dos bandas de 58), `Float` y con el `printWhen` de
siempre, que recibe `$P{plantillaDeCategorias}` como plantilla, `$P{bloquesDeCategorias}` como data
source y los cuatro `col*`. El título del detalle sigue en `y=508`: 6 pt bajo el subreport, que
sumados a los 10 del final de la banda de gastos dan los 16 de hoy. Así cada texto cae en la misma
posición que antes.

Descartadas:
- **Dos `datasetRun` de la misma tabla.** Una tabla tiene un solo `datasetRun`: usarla dos veces es
  copiarla, que es lo que hay hoy.
- **Un subreport por bloque, usado dos veces.** La tabla queda una vez, pero el elemento del
  subreport y sus parámetros (`col*`, título, `sinFilas`) se repiten. Pasar
  `$P{REPORT_PARAMETERS_MAP}` evitaría repetir los `col*`, pero arrastra al subreport los parámetros
  internos del reporte padre (`REPORT_DATA_SOURCE`, `JASPER_REPORT`…) y deja implícito qué recibe.
- **Un `list` sobre los bloques con la tabla dentro, sin subreport.** Una sola plantilla, pero una
  celda de `list` no se parte entre páginas como una banda, y `conMuchasCategoriasLasTablasPasanDePaginaYConservanElOrden`
  necesita que la tabla de un bloque pase de página.
- **Una sola tabla con grupos por tipo.** El título de cada bloque y su «sin movimientos» tendrían que
  salir como filas o como cabeceras de grupo de cada columna: más plantilla para el mismo dibujo.

La plantilla del subreport se pasa compilada, como parámetro `plantillaDeCategorias`
(`net.sf.jasperreports.engine.JasperReport`): Jasper solo carga por ruta un `.jasper` ya compilado, y
el proyecto compila las plantillas en la primera petición, no en el build. El adapter cachea las dos
juntas en un record privado `Plantillas(JasperReport resumen, JasperReport categorias)`, con el mismo
doble chequeo que hoy.

Los bloques viajan como mapas, igual que las filas: `JRMapCollectionDataSource` de dos mapas
`{titulo, sinFilas, filas}` armados con `tituloDeIngresos`/`sinIngresos`/`categoriasDeIngreso` y sus
pares de gastos. `VistaDelResumen` no cambia: agruparlos en un record `BloqueDeCategorias` movería
media vista y sus tests sin que la plantilla gane nada.

### 2. El test lee los parámetros de las plantillas compiladas

`JasperReport.getParameters()` da los declarados; se filtran los `isSystemDefined()`. El test compara
por igualdad de conjuntos, en los tres saltos:

- las claves de `parametros(vista)` contra los de `resumen-general.jrxml`;
- los `JRSubreport.getParameters()` del elemento subreport de la banda `title` contra los de
  `resumen-categorias.jrxml`;
- los parámetros del `datasetRun` de la tabla (el `StandardTable` del `JRComponentElement` de la banda
  `detail` del subreport) contra los del dataset `categorias`.

Cada aserción nombra el salto, y AssertJ muestra qué nombres faltan o sobran.

Descartado: **construir el mapa por reflexión** sobre los componentes de `VistaDelResumen`. Quita el
nombre repetido del mapa, pero no todos los parámetros son un campo con el mismo nombre (`grafica` es
un `GraficaRenderable`, los `col*` salen de records anidados, las listas se vuelven data sources), así
que la reflexión necesitaría excepciones, y un campo renombrado en el record seguiría rompiendo el PDF
en silencio. El test cubre los dos casos sin magia.

### 3. Los formatos, campos de `TextosDelResumen`

`NumberFormat` no es seguro entre hilos, por eso no se guarda en un campo estático. `TextosDelResumen`
ya es una instancia por resumen (`ReportePdfUseCase.resumen` la crea dentro del `Mono.defer`), así que
sus tres formatos (`montos` con hasta 2 decimales, `enteros`, `porcentajes` con 1 decimal fijo) pasan a
campos `final` creados en el constructor. El javadoc de la clase dice que una instancia no se comparte
entre peticiones. No lleva test propio: el número de formatos creados no se observa desde fuera, y
`TextosDelResumenTest` ya fija cada formato en `es` y en `en`.

### 4. «Igual que antes» se prueba comparando posiciones

Antes de tocar nada se vuelcan, para `VistaMother.conMovimientos()`, `conFilasLargas(false)`,
`conFilasLargas(true)`, `sinIngresos()`, `vacia()` y `conMuchasCategorias(60)`, una línea por texto
del `JasperPrint` aplanado (página, texto, x, y, ancho, alto, fuente) y la caja de la imagen de la
gráfica, a `build/fin-221/antes/`. Después del cambio se vuelca lo mismo a `build/fin-221/despues/` y
`git diff --no-index` entre las dos carpetas tiene que salir vacío en las cinco primeras. En
`conMuchasCategorias(60)`, la única diferencia admitida es la del primer riesgo de abajo: el título de
gastos que pasa a la página siguiente junto con su tabla, con todo lo demás igual; cualquier otra se
trata como regresión. El volcado es un método temporal de
`ResumenJasperAdapterTest` que reusa su `aplanar`, y se borra antes del commit: un golden file
permanente se rompería con cada ajuste de maquetación, empezando por FIN-224. El probador mira además
los PDF reales, en `es` y en `en`, leídos como imagen.

## Risks / Trade-offs

- **Cortes de página.** Una banda del subreport que no cabe en lo que queda de página empieza en la
  siguiente, mientras que hoy el título de gastos puede quedar solo al pie. Con los datos de los tests
  y de `test-data.sql` los bloques caben en la primera página y no cambia nada; en un resumen con
  muchas categorías el cambio deja el título de gastos junto a su tabla, que es lo que FIN-224 pide
  para el detalle.
- **Campos de los mapas sin comprobar.** Un campo mal escrito en el mapa de los bloques sale vacío sin
  error, igual que hoy en las filas. Lo cubren `dibujaLosDosBloquesDeCategorias` y
  `unBloqueSinFilasMuestraSuLineaDeSinMovimientos`, que leen el título, las filas y el «sin
  movimientos» de cada bloque.
