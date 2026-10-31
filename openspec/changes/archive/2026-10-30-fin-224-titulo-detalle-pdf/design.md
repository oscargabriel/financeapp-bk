# Design

## Context

`resumen-general.jrxml` (JasperReports 7.1.0) tiene hoy, en orden de llenado: la banda `title`
(encabezado, gráfica, el subreport de categorías y, al final, el título del detalle con
`positionType="Float"`), la banda `columnHeader` con los siete encabezados y la banda `detail` de
17 pt. Jasper imprime `columnHeader` después de `title` en la primera página del detalle y lo repite
al comienzo de cada página siguiente, pero no lo ata al último elemento de `title`: si el título
cabe al pie y los 24 pt de encabezados no, o caben los encabezados y no la primera fila, los separa.

## Decisions

### 1. Dos grupos sobre todo el detalle: el título con `minDetailsToStartFromTop` y los encabezados reimpresos

La plantilla declara dos grupos con la expresión constante `Boolean.TRUE`, así que cada uno abarca
el detalle completo y su cabecera se imprime una vez, antes de la primera fila:

- `detalle`, el exterior, con `minDetailsToStartFromTop="1"`. Su cabecera es una banda de 20 pt con
  el título del detalle. Si después de imprimirla y de imprimir la del grupo interior no cabe ninguna
  fila en la página, Jasper lleva las dos cabeceras a la página siguiente, donde la fila sí cabe.
- `columnas`, el interior, con `reprintHeaderOnEachPage="true"`. Su cabecera es la banda de 24 pt
  que hoy es `columnHeader`, sin cambios. Se repite al comienzo de cada página del detalle; como el
  título está en la cabecera del otro grupo, que no se reimprime, no lo arrastra.

La banda `columnHeader` desaparece: con ella, los encabezados se imprimirían también encima del
título en la página donde arranca el detalle. Las dos bandas nuevas conservan
`printWhenExpression` `!$P{vacio}`, como hoy el título y `columnHeader`.

Comprobado al proponer con la plantilla modificada y un test temporal: de 1 a 60 categorías por
tipo, el título, «Fecha» y la primera fila quedan siempre en la misma página (hoy fallan 8, 9, 34 y
35); con 120 filas del detalle, cada página después de la primera trae «Fecha» una vez, el título
sale una sola vez y no se pierde ni se repite ninguna fila; y el rango vacío dibuja los mismos textos
en las mismas posiciones.

Descartadas:

- **El título dentro de `columnHeader`, con un `printWhenExpression` que lo muestre solo la primera
  vez.** Jasper no da una variable fiable para «la primera página del detalle» (`REPORT_COUNT` ya
  cuenta la fila que provocó el salto cuando se llena la cabecera de la página nueva), y aunque la
  hubiera, nada impide que título y encabezados queden al pie sin la primera fila.
- **Un solo grupo con el título y los encabezados, reimpreso en cada página.** Repite el título en
  cada página, contra el segundo criterio de FIN-224.
- **`minHeightToStartNewPage` con la suma de las alturas (16 + 24 + 17).** Es un número que hay que
  mantener a mano junto a las bandas, y no cubre una primera fila que se estira a dos líneas:
  título y encabezados quedarían al pie sin ella. `minDetailsToStartFromTop` cuenta filas, no
  puntos, y Jasper mide la fila real.

### 2. Las mismas posiciones que hoy

La banda `title` pasa de 528 a 508 pt: termina 6 pt debajo del subreport de categorías (que ocupa
de 386 a 502), la misma separación que hoy hay entre el subreport y el título. Jasper conserva el
espacio libre del fondo de una banda cuando la estira, así que esos 6 pt siguen debajo de las tablas
cualquiera que sea su largo. La cabecera del grupo `detalle` mide 20 pt con el título en `y=0`
(16 pt de alto), que deja los mismos 4 pt de hoy hasta los encabezados. El comentario de medidas de
las columnas pasa, sin cambios, de encima de `columnHeader` a encima del grupo `columnas`.

### 3. El test barre el largo de las tablas en vez de fijar un caso

Qué número de categorías deja el título al pie depende de todas las medidas de la página (márgenes,
gráfica, alto de las filas de categorías). Un test con un número fijo, el 9 de hoy, pasaría sin
probar nada el día que una de esas medidas cambie. El test recorre de 1 a 40 categorías por tipo,
que cubre los cuatro casos que hoy fallan y más de una página completa de tablas, y en cada uno
exige que el título, el primer «Fecha» y la primera fila estén en la misma página, en ese orden de
arriba abajo. Cuesta 40 llenados con la plantilla ya compilada; el test temporal de la propuesta los
corrió en unos segundos.

## Risks / Trade-offs

- **Un grupo por estructura, no por datos.** Los dos grupos no agrupan nada: existen para tener
  cabeceras con reglas de paginación propias. El comentario de cabecera de la plantilla lo dice, para
  que nadie los borre por inútiles.
- **`minDetailsToStartFromTop` en Jasper 7.** Existe en `JRGroup` de 7.1.0 y el experimento lo
  confirmó; si una versión futura cambia su comportamiento, el test del barrido falla.
