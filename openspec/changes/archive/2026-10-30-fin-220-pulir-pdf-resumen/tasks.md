# Tasks

Sin design.md: el change no elige entre alternativas, ajusta medidas. Las de abajo salen de renderizar
el PDF de `VistaMother.conFilasLargas` sobre `dev` (después de FIN-210) y de medir los textos con las
DejaVu de `jasperreports-fonts` a 8 pt (normal / negrita): «27/10/2026» 46,1 / 50,4; «Expense» 33,9;
«Mercado para el paseo» 91,3; «Entretenimiento» 64,9; «Bancolombia Nómina» 85,3; «Cuenta en
dólares» 73,2; «-1.241.500,75 COP» 75,6; «Monto en la cuenta» 77,1 / 86,9; «Amount in account»
75,7 / 84,8 (los dos encabezados de monto en la cuenta ocupan dos líneas en los dos idiomas).

## 1. Plantilla del resumen y aviso en inglés

Sin skills de dominio: el grupo no toca nada de la tabla de `tareas-jira`.

- [x] 1.1 Tests de la maquetación, en rojo.
  - `ResumenJasperAdapter.llenar(JasperReport, VistaDelResumen)` pasa de `private` a visible en el
    paquete, como `plantilla()`, para que el test mire el `JasperPrint`.
  - `VistaMother.conFilasLargas(boolean)`: dos filas más al final del detalle, con el tipo de gasto
    del idioma: `("24/10/2026", gasto, "Mercado para el paseo", "Mercado", "Bancolombia Nómina",
    "-350.000 COP", "")` y `("23/10/2026", gasto, "Regalo de cumpleaños para la abuela", "Regalos",
    "Efectivo", "-120.000 COP", "")` (la descripción ocupa dos líneas a propósito). Los tests que ya
    usan ese Mother siguen pasando: solo miran textos que contiene.
  - `ResumenJasperAdapterTest`: un helper privado que recorre las páginas del `JasperPrint` de
    `adapter.llenar(adapter.plantilla(), vista)` y aplana los `JRPrintFrame` (las tablas de
    categorías) sumando su `x`/`y`, y devuelve por cada `JRPrintText` su `getFullText()`, `x`, `y`,
    ancho, alto y `getFontName()`; y otro que da el `JRPrintImage` de la gráfica. Tests nuevos, sobre
    `conFilasLargas(false)` salvo el último:
    - `losEncabezadosDeLasTablasDeCategoriasVanEnNegrita`: los «Categoría», «Total», «%» y
      «Movimientos» que caen entre «Ingresos por categoría» y «Detalle de movimientos» llevan la fuente
      `DejaVu Sans Bold`. Ya pasa hoy (`style="Negrita"` desde FIN-209): fija el criterio 1, no se
      ve fallar.
    - `elTituloDelDetalleQuedaJuntoASusEncabezados`: entre el borde inferior de «Detalle de
      movimientos» y el borde superior del encabezado «Fecha» hay como mucho 6 pt (hoy 22).
    - `losEncabezadosDelDetalleNoTocanLaPrimeraFila`: la fila «27/10/2026» empieza al menos 3 pt bajo
      el borde inferior del encabezado «Fecha» (hoy 0).
    - `unaFilaDeDosLineasNoSePegaALaSiguiente`: el texto «Regalo de cumpleaños para la abuela» mide
      más de 14 pt de alto (bajó de línea) y nada de la fila siguiente empieza a menos de 3 pt de su
      borde inferior; lo mismo entre «27/10/2026» y «26/10/2026» (hoy 0).
    - `bancolombiaNominaCabeEnUnaLinea`: su texto mide 14 pt de alto, no se estiró (hoy baja de línea
      en 78 pt).
    - `laDescripcionQuedaSeparadaDeLaCategoria`: en la fila de «Mercado para el paseo», el texto de
      «Mercado» empieza al menos 10 pt después del borde derecho del de la descripción (hoy 4).
    - `laGraficaNoTocaElBloqueDeIngresos`: «Ingresos por categoría» empieza al menos 6 pt bajo el borde
      inferior de la imagen de la gráfica (hoy 0).
    - `laMaquetacionDelDetalleSeSostieneEnIngles`: con `conFilasLargas(true)`, «Amount in account»
      cabe en el alto del encabezado (no se corta) y «Bancolombia Nómina» sigue en una línea.
  - Verifica: `.\gradlew.bat test --tests "*ResumenJasperAdapterTest"` con los nuevos en rojo por la
    medida que dice cada uno, salvo el de la negrita, y los que ya existían en verde.
- [x] 1.2 `src/main/resources/reportes/resumen-general.jrxml`:
  - Banda `title`: de 538 a 528. Bajo la gráfica (imagen en `y=158`, alto 220) todo baja 8 pt: el
    aviso y el título de ingresos a `y=386`, su tabla a 404, el título de gastos a 444, su tabla a 462
    y el título del detalle a 508 (termina en 524; quedan 4 pt).
  - `columnHeader`: alto de 26 a 24; sus siete elementos de alto 26 a 20, con `vTextAlign="Bottom"`.
  - `detail`: la banda de 14 a 17; los elementos siguen en `y=0` con alto 14 y `textAdjust="StretchHeight"`.
    Jasper conserva el espacio libre bajo el elemento más bajo cuando la banda se estira. Si el test de
    la fila de dos líneas muestra que no lo conserva, los elementos pasan a alto 17 con
    `<box bottomPadding="3"/>`.
  - Columnas, iguales en `columnHeader` y `detail` (x / ancho): Fecha 0 / 50, Tipo 54 / 36,
    Descripción 94 / 86, Categoría 190 / 68 (10 pt desde la descripción), Cuenta 264 / 88, Monto
    356 / 78, Monto en la cuenta 438 / 77.
  - El comentario de las columnas del detalle se reescribe con estas medidas y los textos más largos
    de cada una (los de la cabecera de este archivo), sin historia.
  - Verifica: `.\gradlew.bat test --tests "*ResumenJasperAdapterTest"` todo en verde, también
    `lasColumnasDelDetalleNoSePeganNiPartenLasPalabrasEnEspanol`, `...EnIngles` y
    `conMuchasCategoriasLasTablasPasanDePaginaYConservanElOrden`.
- [x] 1.3 Aviso del rango vacío en inglés. Primero `TextosDelResumenTest.unRangoVacioTraeElAvisoYTotalesEnCeroSinFilas`
  espera «There is no income or expense in the selected range.» y se ve fallar; después
  `reporte.resumen.vacio` de `src/main/resources/messages_en.properties` cambia a ese texto.
  `messages.properties` no cambia. Verifica: `.\gradlew.bat test --tests "*TextosDelResumenTest"` en
  verde.

## 2. Verificación

- [x] 2.1 `.\gradlew.bat build` (suite y cobertura) y la colección Bruno con
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`, los dos en verde, con los
  conteos reales.
- [x] 2.2 Verificación manual (`probador`, con la 2.1 en verde): levantar la app de la rama en el 8081
  con `servidores.ps1 -Levantar`, descargar como `dev@` (token con `.claude/scripts/token-dev.ps1`;
  nunca `prueba@`) el resumen del mes en curso y el del mes anterior, y leer cada PDF como imagen
  (`Read` del archivo). Comprobar los criterios de FIN-220: encabezados de categorías en negrita, sin
  hueco entre «Detalle de movimientos» y sus encabezados, encabezados separados de la primera fila,
  filas de dos líneas separadas de la siguiente, «Bancolombia Nómina» en una línea, descripción
  separada de la categoría («Mercado para el paseo» / «Mercado», «Regalo de cumpleaños» / «Regalos»)
  y la leyenda de la gráfica separada del bloque de ingresos. Repetir en inglés con
  `PATCH /api/users/me` `language=en` y un token nuevo, más un rango sin movimientos que traiga
  «There is no income or expense in the selected range.»; devolver `dev@` a `es` y apagar con
  `servidores.ps1 -Detener` al terminar.

## Workflow follow-up

- Archivar el change en la misma rama antes del PR.
