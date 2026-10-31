# Tasks

Refactor sin cambio de comportamiento (`skip_specs: true`). Las medidas y las decisiones están en
`design.md`; todo el trabajo cae en el módulo `reportes`:

- `src/main/resources/reportes/resumen-general.jrxml` y `resumen-categorias.jrxml` (nuevo).
- `src/main/java/com/oscargabriel/financeapp/reportes/infrastructure/adapter/out/pdf/ResumenJasperAdapter.java`.
- `src/main/java/com/oscargabriel/financeapp/reportes/application/usecase/TextosDelResumen.java`.
- `src/test/java/com/oscargabriel/financeapp/reportes/infrastructure/adapter/out/pdf/ResumenJasperAdapterTest.java`.

## 1. Volcado del PDF antes del cambio

Sin skills de dominio. **Va antes de tocar cualquier archivo de `src/main`**: es la referencia de
«igual que antes» (`design.md`, decisión 4).

- [x] 1.1 Método temporal `volcarPosiciones()` en `ResumenJasperAdapterTest`, marcado con un
  comentario `// FIN-221 temporal: se borra en 4.2`. Para cada vista de `VistaMother` —
  `conMovimientos()`, `conFilasLargas(false)`, `conFilasLargas(true)`, `sinIngresos()`, `vacia()` y
  `conMuchasCategorias(60)`— llena el `JasperPrint` con `adapter.llenar(adapter.plantilla(), vista)` y
  escribe en `build/fin-221/<carpeta>/<vista>.txt` una línea por elemento de cada página, aplanando los
  `JRPrintFrame` como `aplanar`: `página|texto|x|y|ancho|alto|fuente` por cada `JRPrintText` y
  `página|IMAGEN|x|y|ancho|alto` por cada `JRPrintImage`. `<carpeta>` sale de la propiedad del sistema
  `fin221.carpeta` (sin ella el método no hace nada, así no corre en la suite). Verificación: correr
  `.\gradlew.bat test --tests "*ResumenJasperAdapterTest.volcarPosiciones" -Dfin221.carpeta=antes`
  (si Gradle no pasa la propiedad al JVM de test, leerla de una variable de entorno `FIN221_CARPETA`)
  y comprobar que `build/fin-221/antes/` tiene los seis archivos con contenido.

## 2. Una sola tabla de categorías y parámetros comprobados

Sin skills de dominio: cambia la plantilla y el interior del adapter, no la forma de un puerto,
adapter o modelo.

- [x] 2.1 Test de los parámetros de la plantilla principal, sobre el código de hoy.
  - `ResumenJasperAdapter.parametros(VistaDelResumen)` pasa de `private` a visible en el paquete.
  - `ResumenJasperAdapterTest.losParametrosDelAdapterSonLosQueDeclaraLaPlantilla`: los nombres de
    `adapter.plantilla().getParameters()` sin los `isSystemDefined()` son exactamente las claves de
    `adapter.parametros(VistaMother.conMovimientos())` (`containsExactlyInAnyOrderElementsOf`, con
    `.as("mapa del adapter contra resumen-general.jrxml")`).
  - Hoy pasa. Verlo fallar a mano: comentar un `p.put` (falla nombrando el que falta) y agregar un
    `p.put("sobra", "")` (falla nombrando el que sobra); restaurar los dos.
- [x] 2.2 Subreport `src/main/resources/reportes/resumen-categorias.jrxml` (`design.md`, decisión 1):
  `pageWidth` y `columnWidth` 515, márgenes 0, los mismos estilos `Base` y `Negrita` que la principal,
  parámetros `colNombre`, `colTotal`, `colPorcentaje`, `colMovimientos`, campos `titulo`, `sinFilas` y
  `filas` (`net.sf.jasperreports.engine.JRDataSource`), y el dataset `categorias` tal como está hoy en
  la principal. Banda `detail` de alto 58: el título (`$F{titulo}`, `Negrita`, 11 pt, `x=0 y=0`,
  515 × 16) y la tabla de ingresos de hoy movida a `y=18` (`Float`, alto 30, sin `printWhen`), con
  `$F{filas}` como data source y `$F{sinFilas}` en el parámetro `sinFilas`. Comentario de cabecera
  como el de la principal: qué dibuja, que recorre los dos bloques y que la usa `resumen-general.jrxml`.
- [x] 2.3 `resumen-general.jrxml`:
  - Quitar el dataset `categorias`, los parámetros `tituloDeIngresos`, `sinIngresos`,
    `tituloDeGastos`, `sinGastos`, `categoriasDeIngreso` y `categoriasDeGasto`, y los cuatro elementos
    entre el aviso y el título del detalle (los dos títulos y las dos tablas).
  - Agregar los parámetros `plantillaDeCategorias` (`net.sf.jasperreports.engine.JasperReport`) y
    `bloquesDeCategorias` (`net.sf.jasperreports.engine.JRDataSource`), y un
    `element kind="subreport"` en `x=0 y=386`, 515 × 116, `positionType="Float"`, con
    `printWhenExpression` `!$P{vacio}`, `dataSourceExpression` `$P{bloquesDeCategorias}`, expresión
    `$P{plantillaDeCategorias}` y un `<parameter>` por cada `col*` de categoría.
  - El título del detalle se queda en `y=508`, la banda `title` en 528. Actualizar el comentario de
    cabecera (el detalle es el data source principal; las categorías, un subreport sobre los dos
    bloques).
- [x] 2.4 `ResumenJasperAdapter`:
  - Record privado `Plantillas(JasperReport resumen, JasperReport categorias)`; el campo `compilada`
    pasa a `volatile Plantillas compiladas`, y `plantilla()` a `plantillas()`, con el mismo doble
    chequeo. `compilar()` recibe la ruta y compila una; la constante `PLANTILLA` se vuelve
    `RESUMEN` y se suma `CATEGORIAS = "/reportes/resumen-categorias.jrxml"`.
  - `llenar(Plantillas, VistaDelResumen)` y `parametros(Plantillas, VistaDelResumen)`: quitan las seis
    claves de bloques y agregan `plantillaDeCategorias` (`plantillas.categorias()`) y
    `bloquesDeCategorias`, un `JRMapCollectionDataSource` de dos mapas
    `{titulo, sinFilas, filas}`, ingresos y después gastos, con `filas` = `categorias(...)` de hoy.
  - Javadoc de la clase: compila las dos plantillas en la primera petición.
  - `ResumenJasperAdapterTest`: las llamadas a `adapter.plantilla()` y `adapter.llenar(...)` pasan a
    `adapter.plantillas()`; `dosLlamadasReutilizanLaPlantillaCompilada` compara `plantillas()` consigo
    mismo. `volcarPosiciones()` también.
- [x] 2.5 Tests de los dos saltos nuevos (`design.md`, decisión 2), en `ResumenJasperAdapterTest`, con
  un helper privado `declarados(JRParameter[])` que filtra los `isSystemDefined()`:
  - `elSubreportRecibeLosParametrosQueDeclaraSuPlantilla`: el `JRSubreport` de
    `plantillas().resumen().getTitle().getElements()` pasa por `getParameters()` exactamente los
    declarados por `plantillas().categorias()`.
  - `laTablaDeCategoriasRecibeLosParametrosQueDeclaraSuDataset`: el `JRComponentElement` de
    `plantillas().categorias().getDetailSection().getBands()[0]`, cuyo componente es un
    `net.sf.jasperreports.components.table.TableComponent`, pasa por
    `getDatasetRun().getParameters()` exactamente los declarados por el dataset `categorias` de
    `plantillas().categorias().getDatasets()`.
  - `losParametrosDelAdapterSonLosQueDeclaraLaPlantilla` se ajusta a `parametros(plantillas, vista)`.
  - Verlos fallar a mano como en 2.1 (quitar un `<parameter>` del subreport y uno del `datasetRun`) y
    restaurar.
  - Verificación del grupo: `.\gradlew.bat test --tests "*ResumenJasperAdapterTest"` en verde, con
    todos los tests de maquetación de FIN-220 y los de FIN-209 y FIN-210 sin cambiar sus aserciones.

## 3. Formatos una vez por resumen

Sin skills de dominio.

- [x] 3.1 `TextosDelResumen` (`design.md`, decisión 3): campos `private final NumberFormat montos`
  (`getNumberInstance(formato)`, máximo 2 decimales), `enteros` (`getIntegerInstance(formato)`) y
  `porcentajes` (`getNumberInstance(formato)`, 1 decimal mínimo y máximo), creados en el constructor
  después de `formato`. `dinero()`, `entero()` y `porcentaje()` los usan y dejan de crear los suyos.
  Javadoc de la clase: una instancia por resumen, que no se comparte entre peticiones porque
  `NumberFormat` no es seguro entre hilos (`ReportePdfUseCase.resumen` la crea en cada llamada).
  Sin test nuevo: no es observable. Verificación: `.\gradlew.bat test --tests "*TextosDelResumenTest"`
  en verde sin cambiar sus aserciones.

## 4. Verificación

- [x] 4.1 Volcado después del cambio: el mismo comando de 1.1 con la carpeta `despues`, y
  `git diff --no-index build/fin-221/antes build/fin-221/despues`. Vacío para `conMovimientos`,
  `conFilasLargas` en los dos idiomas, `sinIngresos` y `vacia`. En `conMuchasCategorias` solo se
  admite el título de gastos que pasa a la página siguiente junto con su tabla (`design.md`,
  decisión 4); si la diferencia es otra, o si alguno de los cinco primeros difiere, se corrige la
  plantilla antes de seguir. Reportar el resultado del diff.
- [x] 4.2 Borrar `volcarPosiciones()` y lo que solo él usaba de `ResumenJasperAdapterTest`.
- [x] 4.3 `.\gradlew.bat build` (suite y cobertura) y la colección Bruno con
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`, los dos en verde, con los
  conteos reales.
- [x] 4.4 Verificación manual (`probador`, con la 4.3 en verde): levantar la app de la rama en el 8081
  con `servidores.ps1 -Levantar`, descargar como `dev@` (token con `.claude/scripts/token-dev.ps1`;
  nunca `prueba@`) el resumen del mes en curso, y leer el PDF como imagen (`Read` del archivo):
  títulos «Ingresos por categoría» y «Gastos por categoría» con sus tablas, encabezados en negrita, el
  «Sin … en el período» de un bloque vacío si lo hay, y el detalle debajo, con la misma separación que
  dejó FIN-220. Repetir en inglés con `PATCH /api/users/me` `language=en` y un token nuevo, más un
  rango sin movimientos que traiga solo el encabezado y el aviso; devolver `dev@` a `es` y apagar con
  `servidores.ps1 -Detener` al terminar.

## Workflow follow-up

- Archivar el change en la misma rama antes del PR.
