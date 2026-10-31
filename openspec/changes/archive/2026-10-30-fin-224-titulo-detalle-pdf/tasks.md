# Tasks

Las medidas y las decisiones están en `design.md`. Todo el trabajo cae en el módulo `reportes`:

- `src/main/resources/reportes/resumen-general.jrxml`.
- `src/test/java/com/oscargabriel/financeapp/reportes/infrastructure/adapter/out/pdf/ResumenJasperAdapterTest.java`.
- `src/test/java/com/oscargabriel/financeapp/reportes/support/VistaMother.java`.

Ningún archivo Java de `src/main` cambia.

## 1. El título del detalle viaja con sus encabezados y la primera fila

Sin skills de dominio: cambia la plantilla, no la forma de un puerto, adapter o modelo.

- [x] 1.1 Tests que fallan, en `ResumenJasperAdapterTest`:
  - El record `Texto` gana un primer componente `int pagina` (índice desde 0); `textosDe(JasperPrint)`
    se lo pasa a `aplanar` desde el bucle de páginas (`aplanar(pagina.getElements(), i, 0, 0, textos)`).
    Los tests existentes no cambian.
  - `VistaMother.conDetalleLargo(int veces)`: `conMovimientos()` con su `detalle()` repetido `veces`
    veces, mismo patrón que `conMuchasCategorias` (un `new VistaDelResumen(...)` con los campos de `v`
    y la lista nueva). Javadoc de una línea como los demás.
  - `elTituloDelDetalleNoQuedaSoloAlPieDeUnaPagina` (spec: *Título del detalle al pie de una página*):
    para `porTipo` de 1 a 40, `adapter.llenar(adapter.plantillas(), VistaMother.conMuchasCategorias(porTipo))`,
    y en `textosDe` el título «Detalle de movimientos», el primer «Fecha» y la primera fila
    «20/10/2026» tienen la misma `pagina` y `y` creciente en ese orden. Cada aserción lleva
    `.as("con %d categorías por tipo", porTipo)`. Hoy falla con 8 (la primera fila en otra página).
  - `losEncabezadosDelDetalleSeRepitenSinElTitulo` (spec: *Detalle de varias páginas*): con
    `VistaMother.conDetalleLargo(40)` (120 filas, cuatro páginas), «Detalle de movimientos» aparece
    una sola vez, y cada página desde la segunda tiene exactamente un «Fecha», más arriba que todas
    sus filas. Hoy pasa (lo hace `columnHeader`): es la red de que el cambio no rompe la reimpresión.
  - Verificación: `.\gradlew.bat test --tests "*ResumenJasperAdapterTest*"`, con el barrido en rojo
    por la razón esperada y el resto en verde.
- [x] 1.2 `resumen-general.jrxml` (`design.md`, decisiones 1 y 2):
  - Banda `title`: `height` de 528 a 508 y fuera el `textField` de `$P{tituloDelDetalle}` (el último
    elemento, `y=508`).
  - Antes de `<title>`, el grupo `detalle` (`minDetailsToStartFromTop="1"`, expresión
    `Boolean.TRUE`) con una `groupHeader` de 20 pt: `printWhenExpression` `!$P{vacio}` en la banda y
    el título como hoy (`Negrita`, 11 pt, `x=0 y=0`, 515 × 16), sin `positionType` ni `printWhen`
    propios.
  - Después, el grupo `columnas` (`reprintHeaderOnEachPage="true"`, expresión `Boolean.TRUE`) con una
    `groupHeader` de 24 pt: la `printWhenExpression` y los siete encabezados de `columnHeader` tal
    cual. La banda `columnHeader` sale; su comentario de medidas pasa sin cambios encima del grupo
    `columnas`.
  - El comentario de cabecera del archivo dice en una frase que los dos grupos no agrupan datos: el
    exterior lleva el título del detalle a la página de su primera fila y el interior repite los
    encabezados en cada página (FIN-224).
  - Verificación: `.\gradlew.bat test --tests "*ResumenJasperAdapterTest*"` en verde, también
    `elTituloDelDetalleQuedaJuntoASusEncabezados`, `losEncabezadosDelDetalleNoTocanLaPrimeraFila`,
    `elSubreportRecibeLosParametrosQueDeclaraSuPlantilla` y `conElRangoVacioSoloDibujaElEncabezadoYElAviso`
    sin tocarlos.

## 2. Verificación

- [x] 2.1 `.\gradlew.bat build` (suite y cobertura) y la colección Bruno con
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`, los dos en verde, con
  los conteos reales.
- [x] 2.2 Verificación manual (`probador`, con la 2.1 en verde): levantar la app de la rama en el 8081
  con `servidores.ps1 -Levantar`, descargar como `dev@` (token con `.claude/scripts/token-dev.ps1`;
  nunca `prueba@`) el resumen de septiembre de 2026 (`from=2026-09-01&to=2026-09-30`, el mes que
  reprodujo el caso en FIN-220) y leer el PDF como imagen (`Read` del archivo). Comprobar: el título
  del detalle no es el último elemento de ninguna página; está en la misma página que los
  encabezados y la primera fila; los encabezados se repiten en las páginas siguientes sin el título;
  y las tablas de categorías y el resto del encabezado se ven como antes. Reportar en qué página y a
  qué altura quedó el título (con el caso reproducido, arriba de la página 2). Si ese mes ya no deja
  el título cerca del pie, probar otros meses de `dev@` hasta dar con uno que lo haga, y decir cuál.
  Repetir en inglés con `PATCH /api/users/me` `language=en` y un token nuevo; devolver `dev@` a `es`
  y apagar con `servidores.ps1 -Detener` al terminar.

## Workflow follow-up

- Archivar el change en la misma rama antes del PR.
