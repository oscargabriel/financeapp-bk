# Proposal

FIN-224, del epic FIN-208 (Reportes en PDF). Salió de la verificación manual de FIN-220 y se toma
después de FIN-221, que reorganizó las tablas de categorías de la misma banda.

## Why

En el PDF del resumen general, el título del detalle («Detalle» / «Details») puede
quedar solo al pie de una página, con sus encabezados y sus filas en la siguiente. Pasa porque el
título es el último elemento de la banda `title` de `resumen-general.jrxml`, que se estira con las
tablas de categorías, mientras que los encabezados están en `columnHeader`: Jasper no los ata, y si
el título cabe y los encabezados con la primera fila no, los separa. Depende del largo de las tablas,
así que no se ve en todos los meses. Reproducido al proponer con `VistaMother.conMuchasCategorias(n)`:
con 9 y 35 categorías por tipo el título queda solo al pie; con 8 y 34, el título y los encabezados
quedan al pie y la primera fila pasa a la página siguiente.

## What Changes

- **El título del detalle viaja con sus encabezados y la primera fila.** Sale de la banda `title` a
  la cabecera de un grupo del detalle que pide al menos una fila en la página
  (`minDetailsToStartFromTop="1"`): si debajo del título no caben los encabezados y la primera fila,
  los tres pasan juntos a la página siguiente (`design.md`, decisión 1).
- **Los encabezados se repiten sin el título.** Pasan de `columnHeader` a la cabecera de un segundo
  grupo, anidado, que se reimprime en cada página; la banda `columnHeader` desaparece.
- **Ninguna otra posición cambia.** La banda `title` conserva los 6 pt bajo las tablas de
  categorías, y el título del detalle queda a la misma distancia de sus encabezados que dejó FIN-220
  (`design.md`, decisión 2). Comprobado al proponer: en los rangos donde no hay salto, cada texto
  queda en la misma página y la misma `y` que antes.
- **Un test barre el largo de las tablas** de 1 a 40 categorías por tipo, que incluye los cuatro
  casos que hoy fallan, y comprueba que el título, el encabezado «Fecha» y la primera fila caen en la
  misma página (`design.md`, decisión 3). Otro comprueba que en un detalle de varias páginas los
  encabezados se repiten y el título sale una sola vez.

Decisiones del epic FIN-208 que el change respeta: el módulo propio `reportes` con JasperReports
(29-10-2026) y los textos en el idioma del usuario (29-10-2026); no toca ninguna otra.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `reportes`: el requisito *Detalle del resumen general* agrega que el título del detalle no se
  separa de sus encabezados ni de su primera fila, y que los encabezados repetidos no lo arrastran.

## Impact

- `src/main/resources/reportes/resumen-general.jrxml`: la banda `title` pierde el título del
  detalle, la banda `columnHeader` sale y entran dos grupos.
- `ResumenJasperAdapterTest` y `VistaMother` (una vista con un detalle largo).
- Sin cambios en Java de `src/main`, en el API, en `bruno/` ni en `bruno-personal/`.

## Fuera de alcance

- Otros saltos de página del PDF: el título de un bloque de categorías ya pasa con su tabla desde
  FIN-221, y una fila del detalle no se parte (su banda no se divide).
- La comprobación de la imagen de Cloud Run: es FIN-222.
