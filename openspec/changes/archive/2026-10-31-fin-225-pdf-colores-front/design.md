# Design

## Context

Las plantillas `resumen-general.jrxml` y `resumen-categorias.jrxml` declaran cada una los estilos
`Base` (DejaVu Sans 9 pt, por defecto) y `Negrita`, copiados, sin color. `GraficaDelResumen` tiene tres
constantes `Color` propias. La plantilla solo dibuja cadenas ya traducidas (FIN-209, decisión 3): no
sabe si un monto es de un ingreso o si el neto es negativo, porque le llegan como texto.

Al proponer se comprobó con un spike fuera del repo, contra JasperReports 7.1.0, que: una plantilla
de estilos `.jrtx` declarada con `<template><![CDATA["reportes/estilos-del-resumen.jrtx"]]></template>`
se resuelve desde el classpath y su estilo `default="true"` rige los elementos sin estilo; un
`rectangle` con `stretchType="ContainerHeight"` y `printWhenExpression` `$V{REPORT_COUNT} % 2 == 0`
pinta la segunda fila, la cuarta…; el `msg($P{pie}, $V{paginaActual}, $V{PAGE_NUMBER})` de un
`textField` con `evaluationTime="Auto"` y una variable `paginaActual` con `resetType="Page"` da
«Página 1 de 3», «Página 2 de 3»… (al implementar, la variable ganó una `initialValueExpression`:
sin registros nunca se evalúa y el pie salía «Página null de 1»; ver la decisión 4); y `JRXmlTemplateLoader.load(URL)` devuelve los estilos del `.jrtx`
con su `forecolor`.

## Goals / Non-Goals

**Goals:** los colores del tema claro del front en el PDF, cada color definido una vez, el pie de
página y la paginación de FIN-224 intacta.

**Non-Goals:** la fuente Nunito, el logo y el tema oscuro (ver `proposal.md`).

## Decisions

### 1. Una hoja `.jrtx` es la única fuente de los colores, también para la gráfica

`src/main/resources/reportes/estilos-del-resumen.jrtx` tiene todos los estilos (con nombre de rol, no
de color) y las dos plantillas la declaran. Ningún `.jrxml` lleva un hex: un test lo comprueba leyendo
los dos archivos. `Base` y `Negrita` se mudan ahí con los mismos atributos de fuente; `Base` gana
`forecolor="#1B2427"` y sigue siendo el `default`.

La gráfica no es una plantilla: la dibuja JFreeChart en Java. Para no repetir sus colores en
constantes, `PaletaDeLaGrafica` (record nuevo del paquete `pdf`) carga el `.jrtx` con
`JRXmlTemplateLoader` y toma el `forecolor` de cuatro estilos: `GraficaIngresos`, `GraficaGastos`,
`GraficaRejilla` y `Rotulo`. El adapter la carga una vez junto con las plantillas compiladas.

Descartado:
- **Estilos en cada `.jrxml`** (como hoy `Base` y `Negrita`): repite cada hex en las dos plantillas,
  justo lo que el issue pide evitar.
- **Una clase Java con los colores que arme los estilos y los pase por `REPORT_TEMPLATES`**: deja las
  plantillas con nombres de estilo que no se resuelven al leerlas y mueve el diseño visual a código.
- **Constantes `Color` en `GraficaDelResumen` con los hex de los tokens del front**: `#56636a`
  (`--text-muted`) quedaría en dos sitios, el `.jrtx` y la clase.

### 2. Los totales de la banda usan las variantes `-on-dark` del front

El issue pide los totales sobre `#143a40` y en `#0b7a3e` / `#c22a2a`. Sobre ese fondo dan 2,3:1 y
2,1:1 de contraste, por debajo incluso del 3:1 para texto grande, y el criterio de seguir legible en
blanco y negro no se cumple: en gris, verde oscuro y rojo oscuro casi igualan al fondo. El front
resuelve el mismo caso con `--state-success-on-dark` `#4fc98d` y `--state-danger-on-dark` `#ff9b8f`
(unos 5,9:1 y 6,1:1), y el usuario eligió esa opción en el chat del 31-10-2026. `#0b7a3e` se usa en los
ingresos del detalle, sobre blanco (5,6:1). `#c22a2a` no queda en ningún elemento y no entra en el
`.jrtx`.

Descartado: sacar los totales de la banda (contradice el criterio de la banda) y dejar los colores del
issue (ilegibles).

### 3. La plantilla elige el color con booleanos de la vista, no interpretando textos

Los estilos condicionales de un `.jrtx` no se probaron en el spike; dos elementos superpuestos con
`printWhenExpression` opuestas, sí. Para eso la vista gana:

- `VistaDelResumen.netoNegativo` (después de `neto`): `resumen.neto().signum() < 0`.
- `FilaDelDetalle.ingreso` (último componente): `m.tipo() == TipoDelResumen.INGRESO`; en la fila de
  rótulos (`columnasDelDetalle`) va `false`.

Así el neto son dos `textField` (estilo `MontoPositivoSobreBanda` con `!$P{netoNegativo}` y
`MontoNegativoSobreBanda` con `$P{netoNegativo}`) y el monto del detalle otros dos (`MontoDeIngreso`
con `$F{ingreso}` y `Base` con `!$F{ingreso}`). Descartado: comparar `$F{tipo}` con «Ingreso» /
«Income» en la plantilla (ata la plantilla a los textos traducidos, que FIN-209 dejó fuera de ella) o
mirar el signo del texto del neto.

**Rótulos secundarios** (`Rotulo`, `#56636a`): el monto en la moneda de la cuenta, la línea
`sinFilas` de un bloque sin categorías, el aviso de rango vacío y el pie. Las cabeceras de tabla van
en `Negrita` con el color del texto, como en el front.

**Cabeceras de tabla.** Las columnas de la tabla de categorías son contiguas (255 + 110 + 70 + 80 =
515): cada `textField` de cabecera usa `CabeceraDeTabla`, que es `Negrita` con `mode="Opaque"`,
`backcolor="#F1F4F4"` y `<box><bottomPen lineWidth="0.75" lineColor="#E2E8E9"/></box>`. Las del
detalle tienen huecos de 4 pt entre columnas, así que el fondo es un `rectangle` `FondoDeCabecera`
(x 0, y 0, 515 × 21) detrás de los textos y la línea un `line` `LineaDeTabla` en y 21; los textos no
se mueven y la banda sigue en 24.

### 4. El pie va dentro del margen inferior y el patrón llega sin formatear

`bottomMargin` baja de 40 a 24 y entra un `pageFooter` de 16 pt: el área del contenido sigue en
842 − 40 − 40 = 762 pt, así que ninguna fila cambia de página y los tests de FIN-224 no se tocan. El
`textField` (centrado, 515 × 12 en y 4, `Rotulo` a 7 pt) usa `evaluationTime="Auto"` y
`msg($P{piePagina}, $V{paginaActual}, $V{PAGE_NUMBER})`.

Dos ajustes salieron de la verificación manual, con un rango largo cuya tabla de gastos por
categoría se parte. Jasper no imprime el pie en una página a la que se desborda la banda `title`,
así que el aviso y el subreport de categorías pasan del `title` a un grupo `categorias`, de
expresión constante, antes de `detalle`. Además, `paginaActual` se reinicia antes de que
`PAGE_NUMBER` avance, y una página que solo continúa el subreport no la recalcula: su
`initialValueExpression` es `$V{paginaActual} == null ? $V{PAGE_NUMBER} : $V{PAGE_NUMBER} + 1`.

El patrón «Página {0} de {1}» llega como `VistaDelResumen.piePagina`, leído con
`texto("reporte.resumen.pagina")` sin argumentos, que según `TextoTraducidoPort` devuelve el texto
literal. Es la única excepción a «la plantilla no formatea» (FIN-209, decisión 3): el total de páginas
solo se conoce al terminar de llenar, y solo la plantilla lo tiene. Descartado: pasar «Página» y «de»
como dos parámetros (fija el orden de las palabras para todos los idiomas).

### 5. Medidas de la banda

| Elemento | Hoy (x, y, ancho × alto) | Con la banda |
|---|---|---|
| Rectángulo `Banda` | — | 0, 0, 515 × 146 |
| Título (`TituloSobreBanda`, 16 pt) | 0, 0, 515 × 24 | 12, 10, 491 × 24 |
| Rótulos (`RotuloSobreBanda`, negrita) | 0, 34…114 de 16 en 16, 110 × 14 | 12, 42…122 de 16 en 16, 110 × 14 |
| Valores (`ValorSobreBanda` y los de monto) | 110, ídem, 405 × 14 | 122, ídem, 381 × 14 |
| Título de la gráfica (`TituloDeSeccion`) | 0, 140 | 0, 158 |
| Imagen de la gráfica | 0, 158 | 0, 176 |
| Aviso y subreport de categorías | 0, 386 | 0, 0 del grupo `categorias` (banda de 116), justo debajo del `title` (decisión 4) |
| Alto de la banda `title` | 508 | 404 |

Todo lo que está debajo de la banda baja 18 pt; las distancias entre la gráfica, las tablas y el
detalle no cambian, y los tests de FIN-220 y FIN-224 las miden relativas.

## Estilos del `.jrtx`

| Estilo | Atributos | Token del front |
|---|---|---|
| `Base` (default) | DejaVu Sans 9, `forecolor #1B2427` | `--text-body` |
| `Negrita` | `Base` en DejaVu Sans Bold | |
| `Rotulo` | `Base`, `#56636A` | `--text-muted` |
| `TituloDeSeccion` | `Negrita` 11, `#0D6E6A` | `--text-subtitle` |
| `Banda` | Opaque, `backcolor #143A40`, pen 0 | `--surface-dark` |
| `TituloSobreBanda` | `Negrita` 16, `#FFFFFF` | `--text-on-dark` |
| `RotuloSobreBanda` | `Negrita`, `#A9C4C4` | `--text-on-dark-muted` |
| `ValorSobreBanda` | `Base`, `#FFFFFF` | `--text-on-dark` |
| `MontoPositivoSobreBanda` | `Base`, `#4FC98D` | `--state-success-on-dark` |
| `MontoNegativoSobreBanda` | `Base`, `#FF9B8F` | `--state-danger-on-dark` |
| `CabeceraDeTabla` | `Negrita`, Opaque, `backcolor #F1F4F4`, `bottomPen 0.75 #E2E8E9` | `--surface-table-head`, `--border-table` |
| `FondoDeCabecera` | Opaque, `backcolor #F1F4F4`, pen 0 | `--surface-table-head` |
| `LineaDeTabla` | `forecolor #E2E8E9`, pen 0.75 `lineColor #E2E8E9` (sin él, el trazo toma el color de `Base`) | `--border-table` |
| `FilaAlterna` | Opaque, `backcolor #F7F9F9`, pen 0 | `--surface-subtle` |
| `MontoDeIngreso` | `Base`, `#0B7A3E` | `--state-success-text` |
| `GraficaIngresos` | `forecolor #2E9E6A` | `--chart-income` |
| `GraficaGastos` | `forecolor #D4683A` | `--chart-expense` |
| `GraficaRejilla` | `forecolor #E2E8E9` | `--chart-grid` |

`#E2E8E9` aparece en `LineaDeTabla`, `CabeceraDeTabla` y `GraficaRejilla` porque en el front son tres
tokens distintos (`--border-table` y `--chart-grid`) que hoy coinciden; si el front separa uno, se
cambia ese estilo.

## Risks / Trade-offs

- **Un texto sobre fondo de color pierde contraste si alguien cambia un estilo.** `EstilosDelResumenTest`
  calcula el contraste WCAG de cada par texto/fondo de la tabla y exige 4,5:1.
- **Un estilo que falte en el `.jrtx` puede no fallar al compilar**: el nombre de un estilo de una
  plantilla externa se resuelve al llenar. Los tests del adapter llenan las dos plantillas en todos sus caminos
  (con datos, vacía, en inglés), así que lo detectan en la suite.
- **`msg` formatea los números con el locale del JVM.** Con menos de 1.000 páginas no hay separador de
  miles, así que no cambia nada; no se fija `REPORT_LOCALE`.
