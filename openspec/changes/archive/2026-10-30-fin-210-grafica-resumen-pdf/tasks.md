# Tasks

Rutas de Java bajo `src/main/java/com/oscargabriel/financeapp/reportes/` y sus tests bajo
`src/test/java/com/oscargabriel/financeapp/reportes/`, en el mismo paquete. Los textos se prueban con
`compartido/support/TextosReales.puerto()`, comparando el texto completo en los dos idiomas. Las
decisiones citadas son las de `design.md`. `ResumenGeneral` solo se construye con `ResumenGeneral.de`
(en `ReportePdfUseCase` y en los tests); `VistaDelResumen` con `new` en `TextosDelResumen` y en las
cinco fábricas de `support/VistaMother`.

## 1. La serie por periodo en el dominio

Skills: `java-architect`.

- [x] 1.1 `domain/model/AgrupacionDelResumen.java` (enum `DIA`, `SEMANA`, `MES` con
  `static AgrupacionDelResumen para(LocalDate desde, LocalDate hasta)`),
  `domain/model/PeriodoDelResumen.java` (record `inicio`, `fin`, `ingresos`, `gastos`) y
  `domain/model/SerieDelResumen.java` (record `agrupacion`, `periodos`, con
  `static SerieDelResumen de(LocalDate desde, LocalDate hasta, ZoneId zona, List<MovimientoDelResumen>)`;
  decisión 1). Test `domain/model/SerieDelResumenTest`, uno por escenario de *Periodos de la gráfica
  del resumen general*: 62 días → 62 puntos `DIA`; 63 días → `SEMANA`; `2026-10-01`–`2026-12-31` →
  14 semanas, la primera `2026-10-01`–`2026-10-04` y la última `2026-12-28`–`2026-12-31`;
  `2026-01-01`–`2026-12-31` → `SEMANA`; `2026-01-01`–`2027-01-01` → 13 meses, el último
  `2027-01-01`–`2027-01-01`; `2026-01-15`–`2027-03-10` → 15 meses con los bordes recortados; un día
  sin movimientos en cero; un rango de un día → un periodo. Y de *Gráfica de ingresos y gastos*: el
  gasto del `2026-10-05T23:30-05:00` en `America/Bogota` suma en el 5 de octubre; ingresos y gastos
  en series separadas con su `montoBase`; sin movimientos, todos los periodos en cero. Datos con
  `support/ResumenMother`.
- [x] 1.2 `domain/model/ResumenGeneral.java`: componente `SerieDelResumen serie` (al final) que arma
  `de(...)` con `SerieDelResumen.de(desde, hasta, datos.zona(), movimientos)`. Test
  `ResumenGeneralTest`: con `ResumenMother.datosDelMes()` la suma de los ingresos de la serie es
  `ingresos()` y la de los gastos es `gastos()`; los tests existentes siguen en verde.

## 2. Los rótulos de la gráfica

Skills: `java-architect`.

- [x] 2.1 `domain/model/VistaDelResumen.java`: records anidados `Grafica` y `PuntoDeLaGrafica` y el
  componente `Grafica grafica` después de `vacio` (decisión 2). `support/VistaMother`: las cinco
  fábricas pasan una gráfica (`conMovimientos` con unos 5 puntos con montos, `vacia` con sus puntos en
  cero) y una fábrica nueva `conGrafica(int puntos, boolean ingles)` para el grupo 3. Verifica: compila
  y `ResumenJasperAdapterTest` sigue en verde.
- [x] 2.2 `application/usecase/TextosDelResumen.java`: método privado `grafica(ResumenGeneral)` que
  arma la `Grafica` (decisión 2) y se pasa en `vista(...)`. Claves nuevas en `messages.properties` y
  `messages_en.properties`, junto a las `reporte.resumen.*`: `reporte.resumen.grafica`,
  `reporte.resumen.eje.dia`, `.eje.semana`, `.eje.mes`. Tests en `TextosDelResumenTest`, de
  *Rótulos de la gráfica del resumen general*: en español, octubre de 2026 en `COP` → título, `Día`,
  `COP`, `Ingresos`, `Gastos`, primer rótulo `01/10`, `formatoDeMontos` `es-CO` y los montos de cada
  punto; en inglés → `Day`, `Income`, `Expenses`, `10/01`, `en-US`; `2026-12-15`–`2027-01-15` en
  español → primer rótulo `15/12/26`; un rango de semanas → eje `Semana` y rótulo del primer día de
  cada periodo; un rango de más de un año → eje `Mes`/`Month` y rótulos de mes con año (comparar con
  el texto exacto que da `MMM yyyy` en cada `Locale`). `TextosTraducidosTest` en verde con las claves
  nuevas.

## 3. La gráfica en el PDF

Skills: `java-architect`, `dataviz` (colores y marcas de las dos series).

- [x] 3.1 `build.gradle`: `implementation 'org.jfree:jfreechart:1.5.6'` en una variable o línea junto a
  JasperReports, con un comentario de para qué (decisión 5). Verifica:
  `.\gradlew.bat dependencies --configuration runtimeClasspath` muestra `org.jfree:jfreechart:1.5.6`
  sin dependencias propias (el Batik del classpath ya venía con `jasperreports`).
- [x] 3.2 `infrastructure/adapter/out/pdf/GraficaDelResumen.java`: `static JFreeChart crear(Grafica
  grafica, Font letra)` con la forma de la decisión 3 (`XYPlot`, `XYLineAndShapeRenderer`, eje X con
  `NumberTickUnit(paso, formato)` y rango `[-0.5, n - 0.5]`, eje Y con
  `NumberFormat.getNumberInstance(formatoDeMontos)` a dos decimales como máximo, leyenda abajo, sin
  título, la fuente recibida en ejes y leyenda). Test `GraficaDelResumenTest`, con la fuente de
  `FontUtil.getInstance(DefaultJasperReportsContext.getInstance()).getAwtFontFromBundles("DejaVu Sans",
  Font.PLAIN, 7f, Locale.ROOT, false)`: 62 puntos → ticks en 0, 8, …, 56 (8 rótulos) con el rótulo de
  cada índice; 5 puntos → los 5; los nombres de serie y de cada eje; el formato del eje Y da
  `1.500.000` en `es-CO` y `1,500,000` en `en-US`; un punto y todo en cero se dibujan sin excepción
  (`chart.createBufferedImage(515, 220)`); y que no se pisan: para el rótulo más largo de cada
  agrupación (`30/12/26`, `sept 2026` o el que dé `MMM yyyy` en `es-CO`) por el número de rótulos
  visibles, el ancho medido con `FontMetrics` de la fuente cabe en el ancho del área de datos del plot
  dibujado (`ChartRenderingInfo.getPlotInfo().getDataArea()`); y que el eje Y no baja de 0
  (`RangeType.POSITIVE`) y con todo en cero tiene un rango mínimo (`setAutoRangeMinimumSize(10)`): tras
  dibujar, su límite inferior es 0, el superior mayor que 0 y sus rótulos visibles ni se repiten ni
  contienen `-0`, mientras que con datos el límite inferior sigue en 0.
- [x] 3.3 `infrastructure/adapter/out/pdf/GraficaRenderable.java` (extiende
  `AbstractRenderToImageAwareRenderer`, implementa `Graphics2DRenderable`): guarda la `Grafica`; en
  `render(contexto, grafico, area)` pide la fuente a `FontUtil.getInstance(contexto)` con
  `ignoreMissingFont=false` y dibuja `GraficaDelResumen.crear(...).draw(grafico, area)`.
  `ResumenJasperAdapter.parametros`: `p.put("grafica", new GraficaRenderable(vista.grafica()))` y
  `p.put("tituloDeLaGrafica", vista.grafica().titulo())`. `src/main/resources/reportes/resumen-general.jrxml`:
  parámetros `grafica` (`net.sf.jasperreports.renderers.Renderable`) y `tituloDeLaGrafica`, el título y
  el `image` de la decisión 4, y todo lo que sigue a `y=128` baja 238 pt (banda `title` de 300 a 538).
  Tests en `ResumenJasperAdapterTest`: el texto extraído trae el título de la gráfica antes de
  «Ingresos por categoría»; `VistaMother.vacia()` y `conGrafica(1, false)` generan el PDF sin error;
  siguen en verde las columnas, los bloques, el paso de página con muchas categorías y
  `noBloqueaElHiloDesdeElQueSeSuscribe` (BlockHound: JFreeChart y las fuentes también corren en
  `boundedElastic`). Test `GraficaRenderableTest`: `render` sobre el `Graphics2D` de un
  `BufferedImage` deja píxeles que no son del fondo.
- [x] 3.4 Documentación: `docs/api/reportes.md`, sección `GET /api/reports/summary/pdf`, viñeta
  **Gráfica** entre *Encabezado* y los bloques de categorías (dos líneas, moneda base, un punto por
  día hasta 62 días, por semana de lunes a domingo hasta un año y por mes después, periodos en cero,
  bordes recortados, como máximo 8 rótulos) y el rango vacío con la gráfica en cero. El contrato no
  cambia: `docs/api/contrato-api.md` sin tocar. Verifica:
  `grep -n "Gráfica" docs/api/reportes.md`.

## 4. Bruno

Skills: `bruno-cli`.

- [x] 4.1 `bruno/reports/`, con `auth: inherit` y `seq` a partir de 73, copiando
  `resumen-pdf-rango-vacio.yml`: `resumen-pdf-un-dia.yml` (`{{primerDia}}`–`{{primerDia}}`),
  `resumen-pdf-semanas.yml` (un script `before-request` fija `from` 90 días antes de `{{ultimoDia}}`)
  y `resumen-pdf-varios-anios.yml` (`2020-01-01`–`{{ultimoDia}}`, meses), cada uno 200 y
  `application/pdf`, con su `docs` diciendo qué agrupación ejercita. No fallan antes del grupo 3,
  porque el contrato no cambia: cubren que la gráfica se dibuje con los datos reales en cada
  agrupación. Verifica:
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde (con
  `-Objetivo reports` sola da 401: la carpeta usa el `accessToken` que guarda `auth/login`).
- [x] 4.2 `bruno-personal/` (la carpeta de reportes que tenga): `resumen-pdf-un-dia` con la misma ruta,
  parámetros y autenticación que `resumen-pdf-un-dia.yml`, sin ejecutarlo (apunta a Neon y está fuera
  de git).

## 5. Verificación

- [x] 5.1 `.\gradlew.bat build` en verde, con `ArquitecturaTest`, `TextosTraducidosTest`, BlockHound y
  la cobertura (85 % línea, 90 % rama): anotar los conteos reales.
- [x] 5.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde (salida 0,
  sin códigos 4, 5 ni 6): anotar los conteos reales.

## 6. Verificación manual (probador), con el grupo 5 en verde

- [x] 6.1 App de la rama en el 8081 contra la base local, como `dev@financeapp.local` (token con
  `.claude/scripts/token-dev.ps1`; nunca `prueba@`): descargar el resumen del mes en curso, el de los
  últimos 90 días, el de `2020-01-01` a hoy, el de un día y uno de un rango vacío, y abrir cada PDF
  (leerlo como imagen): la gráfica va antes de los bloques de categorías, las dos líneas y la leyenda
  se distinguen, los rótulos del eje X no se pisan, el eje Y usa punto de miles, y el nombre del eje
  `Día`/`Semana`/`Mes` sale con su tilde. En inglés: `PATCH /api/users/me` `language=en`, un token
  nuevo, el resumen del mes (`Income`, `Expenses`, `Day`, coma de miles, fechas `MM/dd`); devolver
  `dev@` a `es` al terminar.
- [ ] 6.2 La imagen (ítem 5 del riesgo del issue; riesgo 1 de `design.md`):
  `docker build -f deployment/Dockerfile -t financeapp-bk:fin-210 .` y levantarla en el 8081 con
  `SPRING_PROFILES_ACTIVE=prod`, los secretos y `CORS_ALLOWED_ORIGINS` de `application-local.yaml` y
  R2DBC contra la base local por `host.docker.internal`, como en 6.2 de FIN-209; descargar el resumen
  del mes de `dev@` y comprobar, leyendo el PDF como imagen, que la gráfica sale con sus textos
  legibles, acentos incluidos (`Día`, `Período`). Si falla por fuentes o librerías nativas, se reporta
  sin tocar la imagen.
  **Omitida por decisión del usuario (30-10-2026):** el probador no puede leer los secretos de
  `application-local.yaml` ni `bruno/.env` (los niega `.claude/settings.json`). La imagen no se probó:
  el riesgo 1 de `design.md` sigue abierto hasta el primer despliegue.

## Workflow follow-up

- Archivar el change en la rama `feature/fin-210-grafica-resumen-pdf` y entregar con `tareas-jira`.
