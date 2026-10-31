# Proposal

FIN-225, del epic FIN-208 (Reportes en PDF). Pedido del usuario el 31-10-2026, al revisar el PDF de
FIN-222: el resumen general es una página en blanco con texto negro y quiere alinearlo con el formato
y los colores del front. Se toma después de FIN-221 (tabla de categorías y parámetros definidos una
vez) y FIN-224 (paginación del detalle), los dos en `Por revisar`.

## Why

El PDF del resumen general no se parece a la app de la que sale: las plantillas
`resumen-general.jrxml` y `resumen-categorias.jrxml` solo tienen los estilos `Base` y `Negrita`, sin
color, y la gráfica dibuja con una paleta propia (azul `#2a78d6`, naranja `#eb6834`) que no es la de
la gráfica de Inicio. Además, un PDF de varias páginas no dice en cuál se está ni cuántas tiene.

## What Changes

- **Una hoja de estilos compartida.** Los colores, la fuente y los estilos de texto del resumen pasan
  a `src/main/resources/reportes/estilos-del-resumen.jrtx`, que las dos plantillas declaran como
  `<template>`; ningún elemento lleva un hex propio. La gráfica lee sus colores de esa misma hoja, así
  que cada color se define una sola vez en el back (`design.md`, decisión 1).
- **Encabezado sobre una banda oscura.** El título, el período, la moneda y los totales van sobre un
  rectángulo `#143a40` (`--surface-dark`), con el título y los valores en blanco y los rótulos en
  `#a9c4c4` (`--text-on-dark-muted`).
- **Totales con color de estado legible sobre la banda.** Ingresos y neto no negativo en `#4fc98d`
  (`--state-success-on-dark`); gastos y neto negativo en `#ff9b8f` (`--state-danger-on-dark`). El
  issue pedía `#0b7a3e` y `#c22a2a`, que sobre `#143a40` dan un contraste de 2,3:1 y 2,1:1 y en blanco
  y negro desaparecen; el usuario eligió en el chat del 31-10-2026 las variantes que el front usa
  sobre `--surface-dark` (`design.md`, decisión 2). `#0b7a3e` queda para los ingresos del detalle.
- **Títulos de sección** (gráfica, ingresos por categoría, gastos por categoría, detalle) en `#0d6e6a`;
  el texto en `#1b2427` y los rótulos secundarios en `#56636a` (`design.md`, decisión 3).
- **Tablas con cabecera y filas alternas.** Las cabeceras de las tablas de categorías y del detalle
  tienen fondo `#f1f4f4` y una línea inferior `#e2e8e9`; las filas del detalle alternan blanco y
  `#f7f9f9`. En el detalle, el monto de un ingreso sale en `#0b7a3e` y el de un gasto en el color del
  texto.
- **La gráfica con los colores de Inicio:** ingresos `#2e9e6a`, gastos `#d4683a`, rejilla `#e2e8e9`,
  rótulos de los ejes y leyenda en `#56636a`. Los gastos siguen discontinuos y con otra marca.
- **Pie de página** «Página n de m» / «Page n of m» en cada página, con la clave
  `reporte.resumen.pagina` en los dos `messages*.properties` (`design.md`, decisión 4). El área útil de
  la página no cambia, así que la paginación de FIN-224 tampoco.
- La vista del resumen gana dos datos para que la plantilla elija el color sin interpretar textos: si
  el neto es negativo y, por fila del detalle, si es un ingreso; y el patrón del pie.

Decisiones del epic FIN-208 que el change respeta: el módulo propio `reportes` con JasperReports
(29-10-2026), la gráfica de líneas de ingresos y gastos (29-10-2026) y los textos en el idioma del
usuario (29-10-2026). La imagen de Cloud Run se comprueba en la revisión desplegada (30-10-2026): el
change no agrega fuentes ni dependencias, solo un recurso dentro de `src/`, que `.dockerignore` ya deja
pasar.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `reportes`: cuatro requisitos nuevos del resumen general: *Encabezado sobre banda*, *Textos y tablas*, *Colores de la gráfica* y *Pie de
  página del resumen general*.

## Impact

- `src/main/resources/reportes/`: `estilos-del-resumen.jrtx` nuevo; `resumen-general.jrxml` y
  `resumen-categorias.jrxml` declaran la hoja y usan sus estilos; `messages.properties` y
  `messages_en.properties` con `reporte.resumen.pagina`.
- `reportes`: `VistaDelResumen` (`netoNegativo`, `piePagina` y `FilaDelDetalle.ingreso`),
  `TextosDelResumen`, `ResumenJasperAdapter`, `GraficaRenderable`, `GraficaDelResumen` y una clase
  nueva, `PaletaDeLaGrafica`.
- Tests: `ResumenJasperAdapterTest`, `GraficaDelResumenTest`, `GraficaRenderableTest`,
  `TextosDelResumenTest`, `VistaMother` y un `EstilosDelResumenTest` nuevo.
- Sin cambios en el API, en `bruno/` ni en `bruno-personal/`: el endpoint responde lo mismo, con otro
  aspecto.

## Fuera de alcance

- La fuente del front (Nunito): obligaría a empaquetarla como extensión de fuentes de Jasper y a
  volver a comprobar la imagen de Cloud Run como en FIN-222. Sigue DejaVu Sans.
- El logo: `logo-finanzas.svg` pide Batik para dibujar SVG.
- El tema oscuro del front: el PDF usa el claro.
- Filas alternas en las tablas de categorías: el issue las pide solo en el detalle.
