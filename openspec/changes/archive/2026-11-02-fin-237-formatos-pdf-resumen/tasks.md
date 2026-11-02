# Tasks

Rutas de Java relativas a `src/{main,test}/java/com/oscargabriel/financeapp/`.

## 1. Los formatos en el resumen

Skills: `java-architect`.

- [x] 1.1 `compartido/domain/model/NumberFormat.java`: `public DecimalFormat decimalFormat(String patron)`,
  una instancia nueva por llamada con los símbolos de la constante, y `format(BigDecimal)` lo usa con
  `#,##0.####` (decisión 3). `NumberFormatTest`, en rojo primero: con `#,##0.##`, `1234567.891` da
  `1.234.567,89` y `1,234,567.89`; con `#,##0.0`, `100` da `100,0` y `100.0`; con `#,##0`, `1000` da `1.000`
  y `1,000`; dos llamadas devuelven instancias distintas. Los tests actuales de `format` siguen en verde.
- [x] 1.2 `reportes/domain/model/DatosDelResumen.java` gana `DateFormat fechas` y `NumberFormat numeros`.
  `puente/DatosDelResumenAdapter.java`: `datos` los toma de `par.getT2().profile()`.
  `reportes/support/ResumenMother.java`: `datos(...)` queda en `DMY` y `DOT_COMMA`, con un
  `datosCon(DateFormat, NumberFormat, MovimientoDelResumen...)` nuevo. `DatosDelResumenAdapterTest`, en rojo
  primero: `traeLosFormatosDelPerfil` con `UserMother.unPerfilConFormatos()` (`ISO`, `COMMA_DOT`), con
  `dadoElReporte` aceptando el perfil.
- [x] 1.3 `reportes/domain/model/VistaDelResumen.java`: `Grafica.formatoDeMontos` pasa de `Locale` a
  `NumberFormat` de `compartido`, y el javadoc lo dice. `reportes/infrastructure/adapter/out/pdf/GraficaDelResumen.java`:
  `ejeY` usa `grafica.formatoDeMontos().decimalFormat("#,##0.##")` y quita `setMaximumFractionDigits`; el
  `java.text.NumberFormat` de `RotuloPorIndice` se queda. `reportes/support/VistaMother.java`, líneas 162-165
  y 182-183: `COMMA_DOT` en inglés y `DOT_COMMA` en español, sin la import de `Locale`.
  `GraficaDelResumenTest`, en rojo primero: textos en inglés con `DOT_COMMA` dan `1.500.000` y `1.500,25` en
  `getNumberFormatOverride`, y textos en español con `COMMA_DOT` dan `1,500,000`; el test actual de la línea
  120 sigue en verde. Va en la misma corrida que 1.4, porque `TextosDelResumen` construye `Grafica`.
- [x] 1.4 `reportes/application/usecase/TextosDelResumen.java` (decisiones 2, 4 y 5): constructor
  `(textos, idioma, DateFormat fechas, NumberFormat numeros)`; `montos`, `enteros` y `porcentajes` como
  `numeros.decimalFormat` con `#,##0.##`, `#,##0` y `#,##0.0`; `vista` escribe el rango con
  `fechas.format(fecha, idioma)` y `fila`, con `m.fecha().atZone(zona).toLocalDate()`; `diaYMes` es `MM/dd`
  solo con `DateFormat.MDY`; `grafica` pasa `numeros`; `rotuloDelMes` conserva
  `"en".equals(idioma.getLanguage()) ? Locale.US : COLOMBIA`. Salen `fechaDelDetalle`, `fechaDelRango` y
  `formato`, y el javadoc de la clase se actualiza. `TextosDelResumenTest`: `es` queda en `DMY` y `DOT_COMMA`, `en`
  en `MDY` y `COMMA_DOT`, el rango esperado de los dos tests de vista pasa a `01/10/2026 – 31/10/2026` y
  `10/01/2026 – 10/31/2026`, y `formatoDeMontos` se compara con el enum. En rojo primero: `en` con `DMY` y
  `DOT_COMMA` (textos en inglés, `01/10/2026 – 31/10/2026`, `15/10/2026`, `1.200.500,75 COP`, `96,7%`, rótulo
  `01/10`, `summary-…`), `es` con `MDY` y `COMMA_DOT` (textos en español, `10/01/2026 – 10/31/2026`,
  `10/15/2026`, `1,200,500.75 COP`, `96.7%`, rótulo `10/01`, `resumen-…`), `ISO` (`2026-10-01 – 2026-10-31`,
  `2026-10-15`, rótulo `01/10`), `DMY_TEXT` en `es` y en `en` (`01/oct/2026`, `01/Oct/2026`, rótulo `01/10`),
  cruce de año con `DMY` en `en` (`15/12/26`) y con `MDY` en `es` (`12/15/26`), y rótulos de mes con `DMY` en
  `en` (`Jan`) y con `MDY` en `es` (el `MMM yyyy` de `es-CO`). Cubre los cinco primeros criterios del issue.
- [x] 1.5 `reportes/application/usecase/ReportePdfUseCase.java` (decisión 2): la validación sigue en el
  `Mono.defer`, y `TextosDelResumen` se crea en un `flatMap` sobre `datos.datos(...)` con `d.fechas()` y
  `d.numeros()`. `ReportePdfUseCaseTest`: el test de la línea 94 pasa a `datosCon(MDY, COMMA_DOT, …)` sin
  cambiar lo que afirma. En rojo primero: `enInglesConFormatosCruzados` (`en` con `DMY` y `DOT_COMMA`:
  `General summary`, `5.300.000 COP`, archivo `summary-…`), `cadaPeticionUsaLosFormatosQueTraenSusDatos` (dos
  llamadas, `DMY` y luego `ISO`) y `conDmyTextEnUnHiloNoBloqueanteNoBloquea` (`datos` con
  `publishOn(Schedulers.parallel())` y `DMY_TEXT`, con BlockHound). Si este último falla por un bloqueo, se
  para y se reporta: `BloqueosPermitidos` no se toca sin decidirlo.
- [x] 1.6 `docs/api/reportes.md`, líneas 448-451: los textos y el nombre del archivo siguen al idioma del
  token; las fechas del rango y del detalle, `dateFormat`, en la zona del usuario; montos, porcentajes y eje Y,
  `numberFormat`; rótulos de día `MM/dd` con `mdy` y `dd/MM` con los demás, y los de mes en el idioma; los
  formatos se leen en cada petición. `docs/arquitectura.md`, líneas 192-193: el ítem pasa a nombrar
  `NumberFormat.forLanguage` y el `Locale` del rótulo de mes de `TextosDelResumen`, porque `AssistantUseCase`
  y `TextosDelBot` ya no lo tienen (FIN-236). Se verifica con `grep -n "es-CO\|en-US" docs/api/reportes.md`, sin
  resultados en esa sección, y `grep -n "COLOMBIA" src/main/java/com/oscargabriel/financeapp/ia/application/usecase/AssistantUseCase.java`,
  sin resultados.

## 2. La columna de la fecha

- [x] 2.1 `src/main/resources/reportes/resumen-general.jrxml` (decisión 6): en la cabecera `columnas` y en la
  fila de `detail`, Fecha pasa a `x=0 width=56`, Tipo a `x=60 width=36` y Descripción a `x=100 width=80`; el
  comentario de las líneas 110-119 se actualiza con la fecha más ancha y sus medidas.
  `reportes/support/VistaMother.java`: `conFechasAnchas()`, con filas `28/sept/2026`, `28/may/2026` y
  `28/Mar/2026`. `ResumenJasperAdapterTest.laFechaMasAnchaNoBajaDeLineaNiSePegaAlTipo`, en rojo primero: el
  texto contiene `28/sept/2026 Gasto` y `28/may/2026 Gasto`, sin `2026Gasto`. Los tests actuales de columnas
  siguen en verde.
- [x] 2.2 `docs/verificaciones-manuales.md`: sección nueva *El PDF del resumen con los formatos del usuario*,
  con `dev@`, en el 8081 y guardando y restaurando `language`, `date_format` y `number_format`. Filas: `en`
  con `dmy-text` y `dot-comma` (textos en inglés, `/Oct/`, separadores `1.234,5`, fecha en una línea, eje Y con
  punto de miles), `PATCH` a `iso` y otro PDF con el mismo token (`2026-10-15`), `es` con `mdy` y `comma-dot`
  (rótulos de día `MM/dd`), y un rango de más de un año (rótulos de mes en el idioma). El PDF se lee con `Read`,
  que muestra también la gráfica. Se nombra FIN-237 en cuándo correrla. Se verifica leyendo la sección.

## 3. Verificación

- [x] 3.1 Skill `verificar`: `gradlew build` y `verificar-bruno.ps1 -RecargarDatos` (equivale a
  `bru run . -r --env local` contra la app de la rama) en verde, con los conteos reales.
- [x] 3.2 Con 3.1 en verde, el `probador` corre la sección de 2.2 y reporta cada fila, más los criterios del
  issue. Lleva en el prompt lo de `front-usa-base-local`.

## Workflow follow-up

- Archivar el change en la rama, abrir el PR a `dev` y mergear: FIN-237 pasa a `Por revisar`.
- FIN-239 trae la copia del contrato al front.
