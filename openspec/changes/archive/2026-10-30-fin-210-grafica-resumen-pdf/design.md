# Design

## Context

Ver proposal.md, *Why*. Lo que dejó FIN-209 y condiciona el diseño:

- `ResumenGeneral.de(desde, hasta, datos)` (dominio) calcula totales, categorías y detalle sobre la
  lista de `MovimientoDelResumen` que trae el puente; cada movimiento tiene `fecha` (`Instant`),
  `tipo` y `montoBase`, y `DatosDelResumen` trae la `zona` del usuario.
- `TextosDelResumen` (`application`) convierte el resumen en `VistaDelResumen`, con todo texto ya
  traducido y formateado (decisión 3 de FIN-209: la plantilla solo dibuja cadenas).
- `ResumenJasperAdapter` llena `resumen-general.jrxml` con la vista como parámetros, dentro de un
  `Mono.fromCallable(...).subscribeOn(boundedElastic())`.
- Las fuentes del PDF son las DejaVu de `jasperreports-fonts`, dentro del jar. La imagen es la
  distroless con `libfreetype` copiada y `-Dsun.awt.fontconfig` apuntando a un `fontconfig.properties`
  sin fuentes del sistema (decisión 10 de FIN-209): AWT no encuentra ninguna fuente por nombre.
- `JRPdfExporter` 7.1.0 dibuja un `net.sf.jasperreports.renderers.Graphics2DRenderable` sobre un
  `Graphics2D` del PDF y, con `forceSvgShapes` en su valor por defecto (`true`), convierte el texto en
  trazos (`createGraphicsShapes`): el PDF no necesita mapear la fuente. Si al implementar el texto
  saliera como texto PDF, lo cubre igual el riesgo 1.

## Goals / Non-Goals

**Goals:**

- La serie por periodo como lógica de dominio, probada sin dibujar nada.
- Lo que el lector ve de la gráfica (puntos, rótulos, leyenda, ejes, formato) probado sobre el objeto
  de la gráfica, sin abrir el PDF: el texto convertido en trazos no se puede extraer.

**Non-Goals:**

- Una gráfica reutilizable por otros PDF: cuando llegue el segundo reporte se decide si se generaliza.
- Mover la plantilla a otra herramienta o precompilarla.

## Decisions

### 1. La serie la calcula el dominio, en `SerieDelResumen`

`reportes/domain/model/SerieDelResumen` (record `agrupacion`, `periodos`) con
`static SerieDelResumen de(LocalDate desde, LocalDate hasta, ZoneId zona, List<MovimientoDelResumen>)`:

- `AgrupacionDelResumen` (`DIA`, `SEMANA`, `MES`) con `static para(desde, hasta)`:
  `ChronoUnit.DAYS.between(desde, hasta) + 1 <= 62` → `DIA`; `!hasta.isAfter(desde.plusYears(1).minusDays(1))`
  → `SEMANA`; si no, `MES`.
- `PeriodoDelResumen(LocalDate inicio, LocalDate fin, BigDecimal ingresos, BigDecimal gastos)`: se
  generan todos los periodos del rango, del más antiguo al más reciente, recortando el primero y el
  último a `desde` y `hasta`. La semana empieza el lunes (`TemporalAdjusters.previousOrSame(MONDAY)`);
  el mes, el día 1.
- Cada movimiento se ubica por `fecha.atZone(zona).toLocalDate()`, como el detalle, y suma su
  `montoBase` en la serie de su tipo. Un movimiento fuera del rango no puede llegar (el puente ya
  corta el día en la zona), pero se ignora en vez de fallar: no hay rama de error para eso.

`ResumenGeneral` gana el componente `SerieDelResumen serie`, que arma `de(...)` con los mismos
movimientos de los totales: las series suman, por construcción, lo que dice el encabezado.

Semana de lunes a domingo en los dos idiomas, aunque en `en-US` la semana empiece el domingo: el mismo
rango da los mismos puntos en los dos idiomas, y solo cambia cómo se rotulan.

«Hasta un año» es hasta el día anterior al mismo día del año siguiente: del 1 de enero al 31 de
diciembre es un año (semanas, aun bisiesto), y un día más pasa a meses. Descartado contar 365 o 366
días: depende de si el rango cruza un 29 de febrero.

### 2. Los rótulos los arma `TextosDelResumen`; el eje Y, la gráfica

`VistaDelResumen` gana el componente `Grafica grafica` (después de `vacio`), un record anidado como
`FilaDeCategoria`:

```java
public record Grafica(String titulo, String ejeX, String ejeY, String serieDeIngresos,
        String serieDeGastos, Locale formatoDeMontos, List<PuntoDeLaGrafica> puntos) {}
public record PuntoDeLaGrafica(String rotulo, BigDecimal ingresos, BigDecimal gastos) {}
```

- `titulo`: clave nueva `reporte.resumen.grafica` («Ingresos y gastos en el período» / «Income and
  expenses over the period»), dibujado por la plantilla como los títulos de los bloques.
- `ejeX`: claves nuevas `reporte.resumen.eje.dia|semana|mes` («Día», «Semana», «Mes» / «Day», «Week»,
  «Month»). `ejeY`: el código de la moneda base.
- `serieDeIngresos` / `serieDeGastos`: las claves existentes `reporte.resumen.ingresos` y `.gastos`.
- `rotulo`: `dd/MM` (es) o `MM/dd` (en) del `inicio` del periodo para `DIA` y `SEMANA`, con `/yy` si
  `desde` y `hasta` son de años distintos; `MMM yyyy` con el `Locale` de formato para `MES`.
- `formatoDeMontos`: el `Locale` que ya usa `TextosDelResumen` (`es-CO` o `en-US`).

Los valores de los puntos viajan como `BigDecimal` y el `Locale`, no como texto: los números del eje Y
los elige la librería según el rango de los datos, así que no se pueden formatear antes. Es la única
excepción a la decisión 3 de FIN-209, y queda acotada: la gráfica formatea con
`NumberFormat.getNumberInstance(formatoDeMontos)` con dos decimales como máximo, la misma regla que
`dinero` sin el código de moneda (que va en el nombre del eje).

### 3. La gráfica con JFreeChart, dibujada como vector

`reportes/infrastructure/adapter/out/pdf/GraficaDelResumen` arma un `JFreeChart` a partir de
`VistaDelResumen.Grafica` y las fuentes; `GraficaRenderable` (extiende
`AbstractRenderToImageAwareRenderer` e implementa `Graphics2DRenderable`, como `DrawChartRendererImpl`
de `jasperreports-charts`) lo dibuja con `chart.draw(grafico, area)` cuando Jasper exporta. La
plantilla recibe el `Renderable` en el parámetro `grafica` y lo pinta con un elemento `image`.

La forma del gráfico:

- `XYPlot` con el índice del punto en X (0, 1, 2…) y `XYLineAndShapeRenderer` con líneas y marcas:
  con un solo punto la serie se ve como una marca.
- Eje X: `NumberAxis` con rango `[-0.5, n - 0.5]` y `NumberTickUnit(paso, formato)`, sin selección
  automática; `paso = max(1, ceil(n / 8))` y el `NumberFormat` del tick devuelve el `rotulo` del
  índice. Así los rótulos salen exactamente en `0, paso, 2·paso…`, como dice la spec.
- Eje Y: `NumberAxis` con `autoRangeIncludesZero` y el formato de la decisión 2. Con todo en cero el
  rango lo fija `autoRangeMinimumSize`, sin error.
- Leyenda abajo con los dos nombres de serie; sin título interno (lo dibuja la plantilla).
- Colores: dos colores categóricos de la paleta de `dataviz`, distinguibles también impresos en gris
  (gastos con trazo discontinuo).

Las fuentes salen de la extensión de Jasper, nunca por nombre de AWT:
`FontUtil.getInstance(contexto).getAwtFontFromBundles("DejaVu Sans", Font.PLAIN, tamaño, locale, false)`.
En la distroless AWT no tiene fuentes del sistema, y `new Font("DejaVu Sans", …)` caería en una lógica
sin glifos; con `ignoreMissingFont=false` un fallo de la extensión sale como excepción en la suite y
no como texto vacío.

Descartado `jasperreports-charts` (el elemento `chart` del `.jrxml`): trae además Batik
(`batik-dom`, `batik-svggen`), el eje de categorías de un `lineChart` no salta rótulos y haría falta un
`JRChartCustomizer` referenciado por nombre de clase, y la forma de la gráfica solo se podría probar
renderizando el PDF. Con JFreeChart directo la misma librería (1.5.6, la versión que usa
`jasperreports-charts` 7.1.0) queda en una clase que se prueba sobre el objeto.

Descartado rasterizar a PNG: el texto pixelado se ve peor al imprimir y el PDF pesa más. Queda como
salida si la verificación manual de la imagen (riesgo 1) muestra que los trazos no salen.

### 4. La plantilla

`resumen-general.jrxml`, banda `title`: después del bloque de totales (termina en `y=128`), el título
de la gráfica (`textField` estilo `Negrita`, 11 pt, como `tituloDeIngresos`) en `y=140` y la imagen
(`element kind="image"`, `515 × 220`, `scaleImage="RetainShape"`, expresión `$P{grafica}`) en
`y=158`, los dos sin `printWhenExpression`. El aviso del rango vacío y todo lo que sigue bajan 238 pt
y la banda pasa de 300 a 538 de alto. Parámetro nuevo `grafica` de clase
`net.sf.jasperreports.renderers.Renderable`.

### 5. Dependencia

`org.jfree:jfreechart:1.5.6` en `build.gradle`, con versión fija (el BOM de Spring Boot no la
gestiona), junto a las de JasperReports y con un comentario de para qué. Está en Maven Central; no
toca el repositorio de Jaspersoft. CVE: los publicados contra JFreeChart (CVE-2023-52070,
CVE-2024-22949, CVE-2024-23076, CVE-2024-23077) son de la 1.5.4, están disputados por el mantenedor y
consisten en excepciones al pasar argumentos inválidos a su API; aquí los datos de la gráfica los arma
el propio servicio, no llegan del request.

## Risks / Trade-offs

- [La distroless no dibuja el texto de la gráfica: AWT sin fontconfig ni fuentes del sistema] → Las
  fuentes vienen de la extensión de Jasper (decisión 3) y el texto sale como trazos, así que no
  debería necesitar nada más que lo que dejó FIN-209. Lo comprueba la verificación manual de la imagen
  (ítem 5 del riesgo del issue): construirla, descargar el PDF y mirarlo. Si falla, se para y se decide
  con el usuario entre ajustar la imagen o rasterizar (decisión 3); no se cambia la base de la imagen
  desde el change.
- [El texto de la gráfica no se puede extraer del PDF para un test] → Los rótulos, la leyenda y los
  formatos se prueban sobre el `JFreeChart` (`GraficaDelResumenTest`); el PDF solo se prueba que se
  genere con la gráfica y en los casos borde.
- [La vista lleva un `Locale` y números sin formatear] → Excepción acotada a la gráfica (decisión 2).
- [Ocho rótulos pueden no caber si un rótulo de mes es largo] → `GraficaDelResumenTest` mide con la
  fuente real el rótulo más largo de cada agrupación y comprueba que los rótulos visibles caben en el
  ancho del área de dibujo.
