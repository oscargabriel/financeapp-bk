# Design

## Context

Ver proposal.md, *Why*. Lo que ya existe y condiciona el diseño:

- `TransactionReportPort.transactions(...)` del core devuelve `TransactionReport`: la lista de
  `ReportedTransaction` del más reciente al más antiguo (programados incluidos, marcados con
  `scheduled(...)`), la moneda base y `totalsByCategory` calculado sobre los no programados.
  `ReportedTransaction` trae `accountId` pero no el nombre de la cuenta, y `AccountPort.list` no
  devuelve las cuentas borradas, cuyos movimientos confirmados siguen en el reporte.
- La zona del usuario está en `UserPort.get(userId)` → `profile().timezone()`; el idioma de la
  petición lo resuelve `IdiomaDeLaPeticion` desde el claim del JWT (el guardado del usuario), y un
  controller lo recibe como argumento `Locale` (`CatalogController`).
- `ReglasDeArquitectura.modulosAislados` nombra los módulos uno por uno.
- `TextosTraducidosTest` solo reconoce claves con prefijo `error.`, `asistente.` o `telegram.`.
- BlockHound corre en toda la suite; el adapter de textos precarga sus bundles.
- La imagen corre en `mcr.microsoft.com/openjdk/jdk:25-distroless` (un JDK, sin shell), con las
  dependencias extraídas en capas y el caché AOT entrenado arrancando la app sin base.

## Goals / Non-Goals

**Goals:**

- Un módulo `reportes` que pueda sumar otros PDF con una operación nueva en su puerto y una
  plantilla más, sin tocar el core.
- Que el PDF cuadre con `GET /api/reports/transactions` por construcción, no por coincidencia.
- Renderizar fuera del event loop, con una prueba que falle si alguien quita el `subscribeOn`.

**Non-Goals:**

- La gráfica (FIN-210). El diseño deja la plantilla y la vista abiertas para sumarla, nada más.
- Paginar o hacer streaming del PDF: se arma entero en memoria.

## Decisions

### 1. El módulo `reportes` y sus puertos

```
reportes/
  domain/model/        MovimientoDelResumen, DatosDelResumen, ResumenGeneral,
                       CategoriaDelResumen, TipoDelResumen, VistaDelResumen, PdfGenerado
  domain/port/in/      ReportePdfPort        resumen(usuario, desde, hasta, idioma)
  domain/port/out/     DatosDelResumenPort   datos(usuario, desde, hasta)
                       GeneradorDePdfPort    resumen(VistaDelResumen)
  application/usecase/ ReportePdfUseCase, TextosDelResumen
  infrastructure/adapter/in/web/   ReportePdfController   GET /reports/summary/pdf
  infrastructure/adapter/out/pdf/  ResumenJasperAdapter
puente/DatosDelResumenAdapter      TransactionReportPort + UserPort del core
```

`ReportePdfPort` lleva una operación por PDF, como pide AGENTS.md (un puerto por controller, una
operación por endpoint); `ReportePdfController` mapea `/reports` como `TransactionReportController`,
que no se toca salvo por el parseo de fechas (decisión 6).

Descartado: poner el endpoint en el core. El epic decidió el módulo propio, y JasperReports no tiene
por qué entrar en el classpath que el core usa en sus tests de slice.

### 2. Los totales los calcula `reportes` sobre la lista que da el puente

El puente pide `transactions(usuario, desde, hasta, ∅, ∅, {INCOME, EXPENSE})`, descarta los que
`TransactionReport.scheduled(t)` marca como programados (la regla es del core, el puente solo la
aplica) y traduce cada movimiento a `MovimientoDelResumen`. `ResumenGeneral.de(desde, hasta, datos)`
suma `montoBase` por tipo y por `(tipo, categoriaId)`, calcula los porcentajes y ordena.

Como el core calcula `totalsByCategory` sumando `amountBase` sobre esa misma lista de no
programados, los totales cuadran por construcción. Se agrupa por `categoriaId`, no por nombre: dos
categorías con el mismo nombre (una borrada y una nueva) son dos filas, igual que en
`totalsByCategory`.

Porcentaje: `total de la categoría / total del tipo × 100`, `HALF_UP` a un decimal; con total del
tipo en cero el bloque no tiene filas. Orden de las categorías: total descendente y nombre en empate,
el mismo `MAYOR_PRIMERO` de `TransactionReport`.

Descartado: mapear `totalsByCategory` del core. `CategoryTotal` no dice el tipo de la categoría ni el
porcentaje, y el puente tendría que deducir el tipo mirando los movimientos: eso es decidir, no
traducir.

Los programados quedan fuera también del detalle (el JSON los lista marcados): en un PDF no hay
marca que los distinga, y el número de movimientos del encabezado tiene que coincidir con las filas
del detalle.

### 3. El texto se arma en `application`, la plantilla solo dibuja

`TextosDelResumen` (como `TextosDelBot`) recibe `TextoTraducidoPort` y el `Locale`, y convierte el
`ResumenGeneral` en `VistaDelResumen`: todos los rótulos (claves `reporte.resumen.*`) y todos los
valores ya formateados como `String`.

- Montos: `NumberFormat.getNumberInstance(es-CO | en-US)`, dos decimales como máximo, más un
  espacio y el código de moneda (`1.905.500 COP`, `1,905,500 COP`). El de la cuenta solo cuando su
  moneda difiere de la base.
- Fechas del detalle: `dd/MM/yyyy` en español y `MM/dd/yyyy` en inglés, en la zona del usuario. El
  rango del encabezado, con `FormatStyle.LONG` del mismo `Locale`.
- Porcentajes: un decimal con el separador del idioma y `%`.
- Tipo: `reporte.resumen.tipo.ingreso` / `.gasto`.

El `.jrxml` recibe la vista como parámetros (`String`) y listas de filas de `String`: no tiene
patrones, ni `$R{}`, ni lógica de idioma.

Descartado: los recursos de Jasper (`REPORT_RESOURCE_BUNDLE`, `$R{clave}`, `pattern` en los campos).
Sería una tercera vía de traducción fuera de *Dos vías para el texto* de `docs/arquitectura.md`,
`TextosTraducidosTest` no vería las claves, `ResourceBundle.getBundle` cae en el idioma de la JVM, y
el formato solo se podría probar renderizando el PDF.

`TextosTraducidosTest.CLAVE_EN_EL_CODIGO` agrega el prefijo `reporte` para que la guardia cubra las
claves nuevas (existencia en los dos idiomas y uso).

### 4. Jasper fuera del event loop, la plantilla compilada una vez

`ResumenJasperAdapter.resumen(vista)` devuelve
`Mono.fromCallable(() -> exportar(llenar(plantilla(), vista))).subscribeOn(Schedulers.boundedElastic())`.
`plantilla()` compila `classpath:reportes/resumen-general.jrxml` la primera vez y guarda el
`JasperReport` (campo `volatile` con doble chequeo, o `Mono.cache()` del compilado): compilar cuesta
segundos y no hace falta repetirlo.

Se compila en la primera petición y no al arrancar: el `RUN` de entrenamiento AOT del `Dockerfile`
y el cold start de Cloud Run no pagan la compilación de un reporte que casi nadie pide.

El compilador es el de JasperReports (`jasperreports-jdt`, ECJ), que resuelve las clases con el
class loader: el `JRJavacCompiler` del JDK usa `java.class.path`, que en el jar de Spring Boot no
incluye las dependencias anidadas.

La prueba de BlockHound (riesgo 4 del issue) suscribe el `Mono` del adapter desde
`Schedulers.parallel()`: sin el `subscribeOn`, `JasperFillManager` lee la plantilla y las fuentes en
un hilo no bloqueante y falla con `BlockingOperationError`.

### 5. Fuentes dentro del jar

`jasperreports-fonts` trae DejaVu como extensión de fuentes. La plantilla define un estilo por
defecto con `fontName="DejaVu Sans"`, `pdfEncoding="Identity-H"` y `isPdfEmbedded="true"`, que
heredan todos los textos: el PDF no depende de las fuentes del sistema y las tildes y la `ñ` salen
bien.

### 6. Validación de fechas compartida

`parseDay` de `TransactionReportController` sale a
`compartido/infrastructure/adapter/in/web/DiaDelQuery.parse(valor, campo)` (con el patrón
`FORMATO_DIA` y la excepción `VALIDATION_ERROR`), y la usan los dos controllers. `parseOptionalDay`
se queda en `TransactionReportController` llamando a la compartida. `from` posterior a `to` lo valida
`ReportePdfUseCase` dentro de su `Mono.defer`, con la clave existente
`error.reporte.fecha-inicial-posterior` en el campo `from`, antes de consultar nada.

Descartado: copiar `parseDay` en el controller nuevo. Son las mismas reglas del contrato y se
separarían en el primer cambio.

### 7. El nombre de la cuenta viaja en `ReportedTransaction`

`ReportedTransaction` gana `String accountName` (después de `accountId`), y
`TransactionReportR2dbcAdapter.SQL_CONFIRMADOS` hace `JOIN finance.accounts a ON a.id = t.account_id`
y selecciona `a.name AS account_name`. El borrado de cuentas es lógico, así que la cuenta borrada
conserva su nombre, como `category_name` con las categorías borradas. `TransactionReportResponse` y
`HomeSummaryResponse` no lo exponen: el JSON no cambia.

Descartado: que el puente pida `AccountPort.list(usuario, true)` y cruce por id. No trae las borradas,
y el detalle mostraría un hueco donde el JSON sí tiene el movimiento.

### 8. La respuesta

`ReportePdfController.summary(jwt, from, to, Locale idioma)` devuelve `Mono<ResponseEntity<byte[]>>`
con `MediaType.APPLICATION_PDF` y `ContentDisposition.attachment().filename(pdf.nombreDeArchivo())`.
El nombre lo arma `ReportePdfUseCase` con la clave `reporte.resumen.archivo`
(`resumen-{0}-{1}.pdf` / `summary-{0}-{1}.pdf`, con las fechas ISO). Los errores siguen saliendo en
JSON por `WebExceptionHandler`, que fija `application/json` sin mirar el `Accept`.

### 9. Dependencias

`net.sf.jasperreports:jasperreports`, `jasperreports-pdf`, `jasperreports-fonts` y
`jasperreports-jdt`, `7.1.0` en una variable como `blockhound`: el BOM de Spring Boot no gestiona
JasperReports. Al proponer no hay CVE publicado para la librería 7.1.0 (los CVE con «JasperReports
7.1.0» son de JasperReports **Server**, otro producto, de 2018-2020). Sus dependencias que sí gestiona
el BOM (Jackson 2, commons-logging) quedan con la versión del BOM.

`jasperreports-pdf` 7.1.0 pide `com.github.librepdf:openpdf:1.3.43.jaspersoft.2`, el fork de OpenPDF
de Jaspersoft, que no está en Maven Central. `build.gradle` agrega su repositorio
(`jaspersoft.jfrog.io/artifactory/third-party-ce-artifacts/`) con `content { includeModule }`
limitado a `openpdf` y `openpdf-parent`: de ahí no se resuelve nada más. Decidido con el usuario al
implementar (30-10-2026) frente a forzar el `openpdf:1.3.43` de Central, que Jasper 7 no prueba. El
precio: el CI y el `docker build` necesitan llegar a ese host.

### 10. La distroless con las librerías de fuentes

JasperReports mide el texto con AWT aun en headless, y `libfontmanager.so` del JDK enlaza
`libfreetype.so.6`, que `jdk:25-distroless` no trae. La imagen final sigue siendo la distroless
(decidido con el usuario, 30-10-2026, frente a correr en `jdk:25-ubuntu`): una etapa intermedia
del Dockerfile, sobre el Azure Linux de Microsoft del que sale la distroless, instala `freetype` (y
lo que `libfontmanager.so` necesite, como `fontconfig`) y la etapa final copia solo esas `.so` y sus
dependencias que la distroless no tenga, en una ruta que el enlazador ya busque. Las fuentes del PDF
siguen dentro del jar (decisión 5): no se instalan fuentes del sistema. Si las librerías no enlazan
con la libc de la distroless, se para y se vuelve a decidir con el usuario.

Al implementarlo: `libfontmanager.so` solo enlaza `libfreetype.so.6`, que trae `libpng16`, `libbz2`,
`libbrotlidec` y `libbrotlicommon` (`libz` y la glibc 2.38 ya están en la distroless); salen de
`azurelinux/base/core:3.0` a `/usr/lib`. Con eso AWT falla después, al inicializar, con «Fontconfig
head is null»: sin fontconfig ni fuentes del sistema no tiene configuración. En vez de instalar
`fontconfig` y fuentes, `deployment/fontconfig.properties` (`version=1`,
`sequence.allfonts=default`) se copia a `/app` y la JVM lo lee con
`-Dsun.awt.fontconfig=/app/fontconfig.properties`, el mismo flag en el `RUN` de entrenamiento y en
el `ENTRYPOINT` para no invalidar el caché AOT.

## Risks / Trade-offs

- [La imagen distroless no renderiza: AWT en Linux puede necesitar `libfreetype`/`libfontconfig`, que
  una distroless puede no traer] → La suite corre en el JDK de la máquina y no lo detecta. Verificación
  manual del grupo 6 de `tasks.md`: construir la imagen, levantarla contra la base local y descargar el PDF. Si
  falla, se para y se decide con el usuario (la imagen es una decisión de AGENTS.md): no se cambia la
  base desde el change. **Ocurrió** (6.2, 30-10-2026): `libfontmanager.so` del JDK no encuentra
  `libfreetype.so.6`, el `UnsatisfiedLinkError` es fatal para Reactor y la petición queda colgada.
  El usuario decidió mantener la distroless y agregarle las librerías: decisión 10.
- [ECJ 3.21, que trae `jasperreports-jdt` 7.1.0, puede no leer las clases del JDK 25] → La primera
  tarea del grupo 3 renderiza el PDF en la suite antes de construir lo demás; si ECJ falla, se para y
  se reporta como descubrimiento con la alternativa (precompilar el `.jrxml` en Gradle a `.jasper`).
- [Sin tope de rango, un rango de años arma el PDF entero en memoria] → Decisión del epic. Con el
  volumen de una persona son pocos miles de filas; si algún día pesa, se agrega un virtualizador de
  Jasper.
- [El primer PDF tras un arranque tarda lo que tarda compilar la plantilla] → Aceptado (decisión 4).
- [`ReportedTransaction` gana un campo que el JSON no usa] → Es el modelo del reporte, no del JSON; el
  `JOIN` es por clave primaria.
