# Tasks

Las medidas, los estilos y las decisiones están en `design.md`. Todo el trabajo cae en el módulo
`reportes` (prefijo `com/oscargabriel/financeapp/reportes/` bajo `src/main/java` y `src/test/java`) y
en `src/main/resources/`:

- `domain/model/VistaDelResumen.java`, `application/usecase/TextosDelResumen.java`.
- `infrastructure/adapter/out/pdf/`: `ResumenJasperAdapter.java`, `GraficaRenderable.java`,
  `GraficaDelResumen.java` y `PaletaDeLaGrafica.java` (nueva).
- `resources/reportes/`: `estilos-del-resumen.jrtx` (nuevo), `resumen-general.jrxml`,
  `resumen-categorias.jrxml`; `resources/messages.properties` y `messages_en.properties`.
- Tests: `TextosDelResumenTest`, `ResumenJasperAdapterTest`, `GraficaDelResumenTest`,
  `GraficaRenderableTest`, `EstilosDelResumenTest` (nuevo, en el paquete `pdf`) y `support/VistaMother`.

Sin cambios en el API, en `bruno/` ni en `bruno-personal/`.

## 1. La vista dice el signo del neto, el tipo de cada fila y el patrón del pie

Skills: `java-architect` (cambia la forma de un record de dominio).

- [x] 1.1 Tests que fallan, en `TextosDelResumenTest`:
  - `laVistaEnEspanolTraeRotulosMontosFechasYPorcentajesDeEsCo` y su par en inglés: el
    `new VistaDelResumen(...)` esperado gana `netoNegativo` `false` después del neto y `piePagina`
    («Página {0} de {1}» / «Page {0} of {1}») como último componente; cada `FilaDelDetalle` gana
    `ingreso` al final (`true` en la fila de «Salario», `false` en las demás y en la de rótulos).
  - `unNetoNegativoMarcaLaVista` (spec: *Neto negativo*): con un resumen de solo gastos,
    `vista.netoNegativo()` es `true`; con neto cero (`unRangoVacioTraeElAvisoYTotalesEnCeroSinFilas`,
    que gana esa aserción) es `false`.
  - Verificación: `.\gradlew.bat test --tests "*TextosDelResumenTest*"` no compila o falla por los
    componentes nuevos.
- [x] 1.2 Implementación:
  - `VistaDelResumen`: `boolean netoNegativo` después de `String neto`, `String piePagina` al final;
    `FilaDelDetalle`: `boolean ingreso` al final. El javadoc de cada record dice en una frase para
    qué los usa la plantilla (elegir el color; el pie lo formatea Jasper con el total de páginas).
  - `TextosDelResumen.vista`: `resumen.neto().signum() < 0`, `texto("reporte.resumen.pagina")` sin
    argumentos (sale literal, `design.md`, decisión 4) y `false` en la fila de rótulos;
    `TextosDelResumen.fila`: `m.tipo() == TipoDelResumen.INGRESO`.
  - `messages.properties`: `reporte.resumen.pagina=Página {0} de {1}`; `messages_en.properties`:
    `reporte.resumen.pagina=Page {0} of {1}`, junto a las demás `reporte.resumen.*`.
  - `VistaMother`: los siete `new VistaDelResumen(...)` y los `new FilaDelDetalle(...)` con los
    componentes nuevos (en `conMovimientos` y `conFilasLargas`, `ingreso` `true` en la fila del
    salario); `piePagina` «Page {0} of {1}» cuando la vista es en inglés. Nuevo
    `conNetoNegativo()`: `conMovimientos()` con neto «-620.000 COP» y `netoNegativo` `true`.
  - El adapter todavía no pasa los datos nuevos: van en la 3.2 junto con su declaración en la
    plantilla, para que `losParametrosDelAdapterSonLosQueDeclaraLaPlantilla` no quede en rojo entre
    grupos.
  - Verificación: `.\gradlew.bat test --tests "*TextosDelResumenTest*"` en verde.

## 2. La hoja de estilos y la gráfica con los colores de Inicio

Sin skills de dominio: un recurso nuevo y un record interno del adapter.

- [x] 2.1 Tests que fallan:
  - `EstilosDelResumenTest` (nuevo, paquete `infrastructure/adapter/out/pdf`), que carga
    `/reportes/estilos-del-resumen.jrtx` con `JRXmlTemplateLoader.load(URL)`:
    - `cadaEstiloTieneElColorDelTokenDelFront`: los estilos y colores de la tabla *Estilos del
      `.jrtx`* de `design.md` (forecolor o backcolor según el estilo).
    - `losTextosSobreFondoDeColorTienenContrasteSuficiente` (spec: *Legible en blanco y negro*):
      contraste WCAG ≥ 4,5 de `TituloSobreBanda`, `RotuloSobreBanda`, `ValorSobreBanda`,
      `MontoPositivoSobreBanda` y `MontoNegativoSobreBanda` contra el backcolor de `Banda`, y de
      `Negrita` contra `FondoDeCabecera`. Una función privada `luminancia(Color)` con la fórmula
      de WCAG 2.
    - `lasPlantillasNoRepitenColores`: el texto de `resumen-general.jrxml` y de
      `resumen-categorias.jrxml` (leídos con `getResourceAsStream`) no tiene ningún
      `#[0-9A-Fa-f]{6}`.
  - `GraficaDelResumenTest`: `crear` recibe la paleta (`PaletaDeLaGrafica.cargar()` en un campo,
    como `letra`); todas las llamadas actuales pasan a `crear(datos, letra, paleta)`. Nuevo
    `usaLosColoresDeLaPaleta` (spec: *Colores de la gráfica*): `getSeriesPaint(0)` `#2e9e6a`,
    `getSeriesPaint(1)` `#d4683a`, las dos `GridlinePaint` `#e2e8e9`, `getTickLabelPaint` y
    `getLabelPaint` de los dos ejes y `getItemPaint` de la leyenda `#56636a`.
  - `GraficaRenderableTest`: `new GraficaRenderable(..., PaletaDeLaGrafica.cargar())`.
  - Verificación: `.\gradlew.bat test --tests "*EstilosDelResumenTest*" --tests "*GraficaDelResumenTest*"`
    en rojo por la hoja que no existe y los colores viejos.
- [x] 2.2 Implementación:
  - `estilos-del-resumen.jrtx` con la tabla de `design.md`: raíz `<jasperTemplate>`, `Base` con
    `default="true"` y los atributos de fuente de hoy (`pdfFontName`, `pdfEncoding="Identity-H"`,
    `pdfEmbedded="true"`), los derivados con `style="Base"` o `style="Negrita"`, los rectángulos con
    `<pen lineWidth="0"/>`. Un comentario de cabecera: es la única fuente de colores del resumen, cada
    estilo nombra su token del front, y la gráfica lee los cuatro de `PaletaDeLaGrafica`.
  - `PaletaDeLaGrafica`: `record PaletaDeLaGrafica(Color ingresos, Color gastos, Color rejilla,
    Color rotulos)` con `static PaletaDeLaGrafica cargar() throws JRException`, que carga el `.jrtx`
    y toma el `getForecolor()` de `GraficaIngresos`, `GraficaGastos`, `GraficaRejilla` y `Rotulo`
    (buscar por nombre con `orElseThrow`). Javadoc: por qué lee el `.jrtx` (`design.md`, decisión 1).
  - `GraficaDelResumen.crear(Grafica, Font, PaletaDeLaGrafica)`: fuera las constantes `INGRESOS`,
    `GASTOS`, `REJILLA` y su comentario; `renderer(paleta)`; la rejilla, `setTickLabelPaint` y
    `setLabelPaint` en `ejeX` y `ejeY`, y `leyenda.setItemPaint`. El trazo discontinuo y las marcas de
    los gastos se quedan (se distinguen en gris).
  - `GraficaRenderable`: el constructor recibe la paleta y la pasa a `crear`; `transient` como la
    gráfica.
  - `ResumenJasperAdapter`: el record `Plantillas` gana `PaletaDeLaGrafica paleta`, que `plantillas()`
    carga con las dos compilaciones (mismo bloque `synchronized`); `parametros` crea
    `new GraficaRenderable(vista.grafica(), plantillas.paleta())`. El javadoc de la clase lo dice.
  - Verificación: `.\gradlew.bat test --tests "*EstilosDelResumenTest*" --tests "*GraficaDelResumenTest*" --tests "*GraficaRenderableTest*"`
    en verde.

## 3. Las plantillas usan la hoja: banda, títulos, tablas, montos y pie

Sin skills de dominio: cambian las plantillas y el mapa de parámetros que ya existe.

- [x] 3.1 Tests que fallan, en `ResumenJasperAdapterTest`:
  - El record `Texto` gana `Color color` (`texto.getForecolor()`) al final; `aplanar` recoge además
    los `JRPrintRectangle` y `JRPrintLine` en una lista aparte (`record Forma(int pagina, String tipo,
    int x, int y, int ancho, int alto, Color fondo, Color linea)`, con `getBackcolor()` y
    `getLinePen().getLineColor()`), con un `formasDe(JasperPrint)` como `textosDe`. Los tests
    existentes no cambian.
  - `elEncabezadoVaSobreLaBandaOscura` (spec: *Encabezado del mes en curso del escenario*): con
    `vistaLlena(false)`, en la página 0 hay un rectángulo de fondo `#143a40` que contiene al título y a
    la fila «Movimientos»; el título y «COP» son `#ffffff`, «Período» y «Neto» `#a9c4c4`, «5.300.000
    COP» y el neto `#4fc98d`, el total de gastos `#ff9b8f`.
  - `unNetoNegativoSaleEnElColorDeGastoSobreLaBanda` (spec: *Neto negativo*): con
    `VistaMother.conNetoNegativo()`, «-620.000 COP» es `#ff9b8f` y aparece una sola vez.
  - `losTitulosDeSeccionSalenEnElColorDeSubtitulo` (spec: *Títulos de sección*): el título de la
    gráfica, «Ingresos por categoría», «Gastos por categoría» y «Detalle de movimientos» son `#0d6e6a`.
  - `lasCabecerasDeCategoriasTienenFondoYLinea` (spec: *Cabeceras de las tablas de categorías*): los
    ocho encabezados de las tablas de categorías tienen `getMode()` `OPAQUE`, backcolor `#f1f4f4` y
    `getLineBox().getBottomPen().getLineColor()` `#e2e8e9`; el test de negrita existente sigue igual.
  - `lasCabecerasDelDetalleTienenFondoYLinea` y `lasFilasDelDetalleAlternan` (spec: *Cabeceras y
    filas del detalle*): con `VistaMother.conMovimientos()`, un rectángulo `#f1f4f4` cubre a «Fecha» y
    una línea `#e2e8e9` queda debajo y encima de la primera fila; hay un solo rectángulo `#f7f9f9`
    en el detalle, a la `y` de la segunda fila («15/10/2026»).
  - `elMontoDeUnIngresoSaleEnVerdeYElDeUnGastoEnElColorDelTexto` (spec: *Monto de un ingreso y de un
    gasto en el detalle*): con `conMovimientos()`, «5.300.000 COP» de la fila del 05/10 es `#0b7a3e`
    (y es el único texto de la fila con ese contenido) y «41.000 COP» `#1b2427`; «10 USD» `#56636a`
    (spec: *Rótulos secundarios*, junto con la línea de `unBloqueSinFilasMuestraSuLineaDeSinMovimientos`,
    que gana la aserción de color, y el aviso y el pie de abajo).
  - `cadaPaginaLlevaSuPie` (spec: *PDF de varias páginas en español*): con
    `VistaMother.conDetalleLargo(40)`, la página i (de n) tiene un texto «Página i+1 de n», `#56636a`,
    por debajo de todo otro texto de la página. `elPieSaleEnIngles` (spec: *Usuario en inglés*): con
    `vistaLlena(true)` de una página, «Page 1 of 1». `conElRangoVacioSoloDibujaElEncabezadoYElAviso`
    gana la aserción «Página 1 de 1» (spec: *Rango vacío*) y el aviso `#56636a`.
  - Verificación: `.\gradlew.bat test --tests "*ResumenJasperAdapterTest*"`, los nuevos en rojo por los
    colores y el pie, y los de FIN-220 y FIN-224 en verde.
- [x] 3.2 `resumen-general.jrxml` (`design.md`, decisiones 1, 3, 4 y 5):
  - Fuera los estilos `Base` y `Negrita`; `<template><![CDATA["reportes/estilos-del-resumen.jrtx"]]></template>`
    al comienzo. Parámetros nuevos `netoNegativo` (`java.lang.Boolean`) y `piePagina`
    (`java.lang.String`), campo `ingreso` (`java.lang.Boolean`), variable `paginaActual`
    (`java.lang.Integer`, `resetType="Page"`, `$V{PAGE_NUMBER}`). En `ResumenJasperAdapter`,
    `parametros` pone `netoNegativo` y `piePagina`, y `detalle(...)` la clave `ingreso` en el mapa
    de cada fila.
  - Banda `title`: las medidas de la tabla de la decisión 5. Un `rectangle` `Banda` como primer
    elemento; título `TituloSobreBanda`; rótulos `RotuloSobreBanda`; período, moneda y movimientos
    `ValorSobreBanda`; ingresos `MontoPositivoSobreBanda`; gastos `MontoNegativoSobreBanda`; el neto
    como dos `textField` en la misma caja con `printWhenExpression` `!$P{netoNegativo}` /
    `$P{netoNegativo}`. Título de la gráfica `TituloDeSeccion` (sin `fontSize` propio); aviso
    `Rotulo`.
  - Grupo `detalle`: el título `TituloDeSeccion`. Grupo `columnas`: `rectangle` `FondoDeCabecera`
    (0, 0, 515 × 21) primero, los siete encabezados como hoy (estilo `Negrita`), y un `line`
    `LineaDeTabla` (0, 21, 515 × 0) al final; la banda sigue en 24.
  - `detail`: un `rectangle` `FilaAlterna` (0, 0, 515 × 17, `stretchType="ContainerHeight"`,
    `printWhenExpression` `$V{REPORT_COUNT} % 2 == 0`) primero; el monto como dos `textField`
    superpuestos (`MontoDeIngreso` con `$F{ingreso}`, sin estilo con `!$F{ingreso}`), los dos con
    `textAdjust="StretchHeight"`; monto en la cuenta con `Rotulo`.
  - `bottomMargin="24"` y un `pageFooter` de 16 con un `textField` `Rotulo` de 7 pt, centrado,
    (0, 4, 515 × 12), `evaluationTime="Auto"`, expresión
    `msg($P{piePagina}, $V{paginaActual}, $V{PAGE_NUMBER})`.
  - El comentario de cabecera nombra la hoja de estilos y el pie (FIN-225) en una frase cada uno; el
    de medidas del detalle no cambia.
- [x] 3.3 `resumen-categorias.jrxml`: fuera `Base` y `Negrita`, el mismo `<template>`; el título del
  bloque con `TituloDeSeccion`; los cuatro `textField` de `columnHeader` con `CabeceraDeTabla` (en vez
  de `Negrita`); el de `noData` con `Rotulo`. El comentario de cabecera nombra la hoja.
- [x] 3.4 Verificación: `.\gradlew.bat test --tests "*reportes*"` en verde, incluidos sin tocarlos
  `elTituloDelDetalleNoQuedaSoloAlPieDeUnaPagina`, `losEncabezadosDelDetalleSeRepitenSinElTitulo`,
  `laGraficaNoTocaElBloqueDeIngresos`, `losParametrosDelAdapterSonLosQueDeclaraLaPlantilla` y
  `elSubreportRecibeLosParametrosQueDeclaraSuPlantilla`.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` (suite y cobertura) y la colección Bruno con
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`, los dos en verde, con los
  conteos reales. `bruno/reports/` del resumen sigue igual: el endpoint no cambia.
- [x] 4.2 Verificación manual (`probador`, con la 4.1 en verde): levantar la app de la rama en el 8081
  con `servidores.ps1 -Levantar`, descargar como `dev@` (token con `.claude/scripts/token-dev.ps1`;
  nunca `prueba@`) el resumen de un mes con ingresos, gastos y un detalle de más de una página
  (`from=2026-09-01&to=2026-09-30`, o el que tenga más movimientos) y leer el PDF como imagen (`Read`
  del archivo). Comprobar en cada página: la banda oscura con el título, el período, la moneda y los
  totales legibles; títulos de sección verde azulado; cabeceras grises con su línea; filas del detalle
  alternas; montos de ingreso en verde; la gráfica con ingresos verde y gastos naranja discontinuo; el
  pie «Página n de m» con el total correcto; y que el título del detalle no quede solo al pie de una
  página (FIN-224). Convertir una página a escala de grises (por ejemplo con `pdftoppm -gray` si está,
  o describir la imagen) y comprobar que los totales de la banda y las cabeceras siguen legibles.
  Repetir en inglés con `PATCH /api/users/me` `language=en` y un token nuevo («Page n of m»); devolver
  `dev@` a `es` y apagar con `servidores.ps1 -Detener` al terminar.
