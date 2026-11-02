# Design

## Context

`TextosDelResumen` saca todos sus formatos de un booleano `ingles`, y `ReportePdfUseCase` la construye
antes de pedir los datos, solo con el idioma del token. `DatosDelResumenAdapter` ya pide el perfil del
usuario en cada PDF para leer la zona, así que los formatos llegan sin otra consulta.

FIN-236 dejó `DateFormat` y `NumberFormat` en `compartido/domain/model`. `DateFormat.format(LocalDate,
Locale)` sirve tal cual. `NumberFormat.format(BigDecimal)` no: da hasta cuatro decimales, y el PDF usa
hasta dos en los montos y en el eje Y, ninguno en la cantidad de movimientos y exactamente uno en los
porcentajes.

## Goals / Non-Goals

**Goals:**

- Que el PDF escriba lo mismo que el resto de la app para el mismo usuario.
- Que el resultado de hoy no cambie para quien tiene los formatos habituales de su idioma, salvo el
  rango, que deja la fecha larga como pide el issue.

**Non-Goals:**

- Cambiar el `Locale` de los rótulos de mes: siguen al idioma por criterio del issue.
- Guardar los formatos en el token: el endpoint y el token no cambian.

## Decisions

### 1. Los formatos llegan en `DatosDelResumen`

`DatosDelResumen` gana `DateFormat fechas` y `NumberFormat numeros`, y `DatosDelResumenAdapter` los toma
de `profile().dateFormat()` y `profile().numberFormat()`. El idioma sigue llegando del controller.

Descartado:

- *Un puerto de salida solo para los formatos*: una segunda lectura de la misma fila, cuando el puente
  ya tiene el perfil.
- *Leerlos del token*: el token no los lleva, y un cambio de formato no se vería hasta renovarlo. FIN-236
  los lee en cada mensaje por la misma razón.

### 2. `TextosDelResumen` se construye con los datos en la mano

El constructor pasa a `TextosDelResumen(textos, idioma, fechas, numeros)`, y `ReportePdfUseCase` lo crea
dentro de un `flatMap` sobre `datos.datos(...)`. La validación del rango invertido sigue antes de
consultar. Se mantiene una instancia por resumen, porque los `DecimalFormat` no son seguros entre hilos.

Descartado: *pasar los formatos en cada llamada a `vista`*. `archivo` y cada `dinero` tendrían que
recibirlos también, y hoy los formatos se crean una sola vez en el constructor (FIN-221).

### 3. `NumberFormat.decimalFormat(String patron)`

Un método público de `compartido` devuelve un `DecimalFormat` nuevo con los símbolos de la constante, y
`format(BigDecimal)` pasa a usarlo. `TextosDelResumen` pide `#,##0.##`, `#,##0` y `#,##0.0`, y
`GraficaDelResumen`, `#,##0.##`. El redondeo sigue en `HALF_EVEN`, igual que `getNumberInstance`, y los
tests actuales de `TextosDelResumenTest` comprueban que `dot-comma` y `comma-dot` escriben lo mismo que
`es-CO` y `en-US`.

Descartado:

- *Usar `format(BigDecimal)`*: mostraría hasta cuatro decimales y un porcentaje de `100` sin su `,0`.
- *Mapear cada código a un `Locale`*: lo descartó la decisión 2 de FIN-236.
- *Copiar los símbolos en `reportes`*: dos definiciones de qué separador usa cada código.

### 4. `Grafica.formatoDeMontos` pasa a ser el `NumberFormat` de `compartido`

Hoy es un `Locale`, y ninguno expresa «inglés con `dot-comma`». `GraficaDelResumen.ejeY` le pide su
`DecimalFormat`. El `Locale` del rótulo de mes queda privado en `TextosDelResumen`: es el único uso que
le queda a `"en".equals(...) ? Locale.US : COLOMBIA`.

Descartado: *un `java.text.NumberFormat` en el record*. No es seguro entre hilos y `VistaDelResumen` cruza
al hilo donde Jasper dibuja.

### 5. El rango y el detalle usan `DateFormat.format(fecha, idioma)`

El rango queda como `01/10/2026 – 31/10/2026`. El detalle convierte con
`m.fecha().atZone(zona).toLocalDate()`, y el idioma solo decide el mes de `dmy-text`. Los rótulos cortos
siguen con patrones propios: `MM/dd` con `DateFormat.MDY` y `dd/MM` con los demás, incluidos `iso` y
`dmy-text`, porque así lo pide el issue.

### 6. La columna de fecha del detalle pasa de 50 a 56 pt

A 8 pt en DejaVu Sans, `27/10/2026` mide 46 pt. Las más anchas de `dmy-text` son `28/may/2026` y
`28/sept/2026`, de unos 53,5 pt según las métricas de la fuente: no caben en 50 y la fecha bajaría de
línea. Fecha pasa a 0 / 56, Tipo a 60 / 36 y Descripción a 100 / 80. Los 6 pt salen de la descripción,
que es la única columna que ya baja de línea por palabras, y Categoría no se mueve. El ancho final lo
confirma un test con esas dos fechas, además de la lectura del PDF real.

Descartado:

- *Bajar la letra de la columna*: quedaría distinta de las demás.
- *Quitar el año o abreviar más el mes*: el formato tiene que ser el mismo del resto de la app.

### 7. `QuienEscucha` no depende del estado del socket (agregada al verificar)

Fuera del alcance original y aprobada por el usuario, porque sin esto el change no se podía verificar.
En Windows build 10.0.26300 el socket que escucha sale con otro estado (`State=0` en los puertos 135 y
445, `6` en la app), también tras reiniciar, y `-State Listen` no lo encuentra: `verificar-bruno.ps1`
abortaba con la app arriba. La causa en Windows no está explicada. `verificar-bruno.ps1` y
`servidores.ps1` lo reconocen ahora por extremo remoto vacío y dueño distinto de 0, sin `Bound`, y
cuando el log dice que la app arrancó en el puerto esperado el error ya no dice que arrancó en otro.

Descartado:

- *Reiniciar y no tocar los scripts*: se probó y siguió igual.
- *Correr Bruno a mano esta vez*: el `probador` depende de `servidores.ps1` y el fallo seguiría en la
  tarea siguiente.

La copia de `financeapp-fr` y el bloque que apaga el jar en `docs/verificaciones-manuales.md` quedan
para FIN-244 y FIN-245.

## Risks / Trade-offs

- [Bruno no puede leer el contenido del PDF, y la cadena real de perfil a PDF queda sin afirmar] → Los
  tests cubren cada tramo, y el `probador` corre una sección nueva de `docs/verificaciones-manuales.md`
  con `dev@` contra la app real. Los requests actuales de `bruno/reports/resumen-pdf-*` siguen comprobando
  que la consulta y el 200 no se rompen.
- [`TextosDelResumen` se construye ahora en el hilo que entrega los datos, y `MMM` de `dmy-text` carga
  datos de idioma] → `vista` ya corría en ese hilo con `MMM yyyy`, así que no es un riesgo nuevo en
  producción. Un test de `ReportePdfUseCaseTest` lo recorre en `Schedulers.parallel()` con BlockHound.
- [La descripción baja de línea un poco antes] → Se acepta: la fila se estira, y
  `lasColumnasDelDetalleNoSePeganNiPartenLasPalabras*` siguen comprobando las columnas.
- [Un usuario en inglés con `dmy` ve otro orden de fecha en el PDF] → Es la decisión del epic del
  02-11-2026.
