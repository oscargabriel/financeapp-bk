# Tasks

Rutas de Java bajo `src/main/java/com/oscargabriel/financeapp/` y sus tests bajo
`src/test/java/com/oscargabriel/financeapp/`, en el mismo paquete. Los textos se prueban con
`compartido/support/TextosReales.puerto()`, comparando el texto completo en los dos idiomas. Las
decisiones citadas son las de `design.md`.

## 1. El core: nombre de la cuenta y fechas compartidas

Skills: `java-architect`.

- [x] 1.1 `core/domain/model/ReportedTransaction.java`: componente `String accountName` después de
  `accountId` (decisión 7). `core/infrastructure/adapter/out/persistence/TransactionReportR2dbcAdapter.java`:
  `SQL_CONFIRMADOS` agrega `JOIN finance.accounts a ON a.id = t.account_id` y `a.name AS account_name`,
  y el mapeo de la fila lo lee. Ajustar `core/support/ReportMother.java` (las 6 construcciones; una
  cuenta con nombre fijo, `Efectivo`). `TransactionReportResponse` y `HomeSummaryResponse` no cambian.
  Verifica: `TransactionReportControllerTest`, `TransactionReportTest` y los tests de Inicio siguen en
  verde (el JSON no cambia); la consulta la cubren `bruno/reports/` en el grupo 5 y el PDF del grupo 6.
- [x] 1.2 `compartido/infrastructure/adapter/in/web/DiaDelQuery.java` (final, constructor privado):
  `static LocalDate parse(String valor, String campo)` con `FORMATO_DIA` y las claves
  `error.validacion.fecha-obligatoria-formato` / `error.validacion.fecha-dia-existente`, movidos de
  `core/infrastructure/adapter/in/web/TransactionReportController.java` (`parseDay`, decisión 6).
  `parseDay` desaparece del controller; `transactions(...)` y `parseOptionalDay` llaman a
  `DiaDelQuery.parse`. Verifica: los casos de fechas de `TransactionReportControllerTest` (falta,
  formato, día inexistente, en `from` y en `to`) siguen en verde sin tocarlos.

## 2. El módulo `reportes`: dominio, textos y caso de uso

Skills: `java-architect`, `java-exceptions`.

- [x] 2.1 `reportes/domain/model/`: `TipoDelResumen` (`INGRESO`, `GASTO`);
  `MovimientoDelResumen(Instant fecha, TipoDelResumen tipo, String descripcion, UUID categoriaId,
  String categoria, String cuenta, BigDecimal montoBase, BigDecimal monto, String moneda)`;
  `DatosDelResumen(String monedaBase, ZoneId zona, List<MovimientoDelResumen> movimientos)`;
  `CategoriaDelResumen(String nombre, BigDecimal total, BigDecimal porcentaje, long cantidad)`;
  `ResumenGeneral(LocalDate desde, LocalDate hasta, String moneda, ZoneId zona, BigDecimal ingresos,
  BigDecimal gastos, BigDecimal neto, int cantidad, List<CategoriaDelResumen> categoriasDeIngreso,
  List<CategoriaDelResumen> categoriasDeGasto, List<MovimientoDelResumen> movimientos)` con
  `static de(LocalDate desde, LocalDate hasta, DatosDelResumen datos)` y `boolean vacio()`
  (decisión 2: agrupa por `categoriaId`, porcentaje `HALF_UP` a un decimal, total descendente y
  nombre en empate, movimientos por fecha descendente). Test `reportes/domain/model/ResumenGeneralTest`:
  totales, neto y cantidad; dos bloques por tipo con porcentaje y orden (incluido el empate); dos
  categorías con el mismo nombre y distinto id son dos filas; un tipo sin movimientos deja su bloque
  vacío; neto negativo; rango vacío (`vacio()`); orden del detalle. Datos en
  `reportes/support/ResumenMother.java`.
- [x] 2.2 `reportes/domain/model/VistaDelResumen.java` (rótulos y valores del encabezado como
  `String`, `List<FilaDeCategoria>` de ingresos y de gastos, `List<FilaDelDetalle>`, el aviso y
  `boolean vacio`; las filas como records anidados de `String`) y
  `reportes/domain/model/PdfGenerado(String nombreDeArchivo, byte[] contenido)`.
  `reportes/application/usecase/TextosDelResumen.java` (final, paquete, como `TextosDelBot`):
  `VistaDelResumen vista(ResumenGeneral resumen)` con el formato de la decisión 3. Claves
  `reporte.resumen.*` en `src/main/resources/messages.properties` y `messages_en.properties`
  (título, rango, moneda, ingresos, gastos, neto, movimientos, bloque de ingresos, bloque de gastos,
  sin ingresos, sin gastos, columnas de las dos tablas, tipo ingreso/gasto, aviso de rango vacío,
  `archivo`). `TextosTraducidosTest.CLAVE_EN_EL_CODIGO` agrega `reporte` a la alternancia y el
  Javadoc de la clase lo nombra. Test `reportes/application/usecase/TextosDelResumenTest`: en `es` y en
  `en`, rótulos, montos (`1.905.500 COP` / `1,905,500 COP`, decimales), monto en la moneda de la cuenta
  solo cuando difiere, fechas `dd/MM/yyyy` / `MM/dd/yyyy` en la zona del usuario (un movimiento a las
  23:30 de Bogotá que en UTC es del día siguiente), porcentaje, rango vacío con el aviso; y
  `TextosTraducidosTest` en verde.
- [x] 2.3 `reportes/domain/port/in/ReportePdfPort.java`
  (`Mono<PdfGenerado> resumen(UUID usuario, LocalDate desde, LocalDate hasta, Locale idioma)`),
  `reportes/domain/port/out/DatosDelResumenPort.java`
  (`Mono<DatosDelResumen> datos(UUID usuario, LocalDate desde, LocalDate hasta)`) y
  `reportes/domain/port/out/GeneradorDePdfPort.java` (`Mono<byte[]> resumen(VistaDelResumen vista)`).
  `reportes/application/usecase/ReportePdfUseCase.java` (`@Service`, `@AllArgsConstructor`, con
  `DatosDelResumenPort`, `GeneradorDePdfPort` y `TextoTraducidoPort`): dentro de `Mono.defer`, `desde`
  posterior a `hasta` lanza `DomainException` `INVALID_INPUT` / `VALIDATION_ERROR` con
  `error.reporte.fecha-inicial-posterior` en el campo `from`; después datos → `ResumenGeneral.de` →
  `TextosDelResumen.vista` → generador → `PdfGenerado` con el nombre de `reporte.resumen.archivo`.
  Test `reportes/application/usecase/ReportePdfUseCaseTest` (mocks de los dos puertos de salida):
  rango invertido sale como error en `from` sin llamar a `datos` ni al generador; nombre
  `resumen-2026-10-01-2026-10-31.pdf` en `es` y `summary-…` en `en`; el generador recibe la vista del
  resumen (totales del escenario) y el contenido sale tal cual.

## 3. El PDF con JasperReports

Skills: `java-architect`.

- [x] 3.1 `build.gradle`: `def jasperreports = '7.1.0'` con el comentario de que el BOM no lo gestiona,
  e `implementation` de `net.sf.jasperreports:jasperreports`, `jasperreports-pdf`, `jasperreports-fonts`
  y `jasperreports-jdt` (decisión 9). Primero una plantilla mínima y el test 3.3 con un solo texto:
  si ECJ no compila la plantilla en Java 25, parar y reportarlo como descubrimiento (design.md,
  riesgos) antes de seguir. Verifica: `.\gradlew.bat dependencies --configuration runtimeClasspath`
  resuelve sin conflictos y el test mínimo pasa.
- [x] 3.2 `src/main/resources/reportes/resumen-general.jrxml`: estilo por defecto DejaVu Sans con
  `Identity-H` e incrustada (decisión 5); encabezado con título, rango, moneda, ingresos, gastos, neto
  y movimientos; los dos bloques de categorías como componentes `table` alimentados por parámetros
  `JRBeanCollectionDataSource` (nombre, total, porcentaje, movimientos; o la línea de «sin ingresos» /
  «sin gastos»); el detalle (fecha, tipo, descripción, categoría, cuenta, monto base, monto de la
  cuenta) como data source principal; con `vacio`, solo el encabezado y el aviso. Solo `String`, sin
  patrones ni `$R{}` (decisión 3).
- [x] 3.3 `reportes/infrastructure/adapter/out/pdf/ResumenJasperAdapter.java` (`@Component`,
  implementa `GeneradorDePdfPort`): compila la plantilla una vez y la guarda; llena y exporta con
  `JasperExportManager.exportReportToPdf` dentro de `Mono.fromCallable(...)
  .subscribeOn(Schedulers.boundedElastic())` (decisión 4). Test
  `reportes/infrastructure/adapter/out/pdf/ResumenJasperAdapterTest`, extrayendo el texto con
  `com.lowagie.text.pdf.parser.PdfTextExtractor` (OpenPDF, que trae `jasperreports-pdf`): el PDF
  empieza por `%PDF`; trae los rótulos y valores de una vista en español con tildes (`Categoría`), las
  filas de los dos bloques y del detalle; con `vacio`, el aviso y ninguna fila; dos llamadas reutilizan
  la plantilla compilada. Riesgo 4 del issue: un test suscribe
  `Mono.just(vista).publishOn(Schedulers.parallel()).flatMap(adapter::resumen)` con `StepVerifier` y
  pasa con BlockHound (sin el `subscribeOn` falla con `BlockingOperationError`). Riesgo 5 del issue: la
  dependencia la cubre 3.1 y este test.

## 4. El puente y el endpoint

Skills: `java-architect`, `bruno-cli`.

- [x] 4.1 `bruno/reports/`, con `seq` a partir de 64 y `auth: inherit` (el token del escenario):
  `resumen-pdf-mes.yml` (`{{primerDia}}`–`{{ultimoDia}}`: 200, `content-type` contiene
  `application/pdf`, `content-disposition` contiene
  `attachment; filename="resumen-{{primerDia}}-{{ultimoDia}}.pdf"`), `resumen-pdf-rango-vacio.yml`
  (`2000-01-01`–`2000-01-31`: 200 y `application/pdf`), `resumen-pdf-sin-from.yml`,
  `resumen-pdf-sin-to.yml`, `resumen-pdf-fecha-mal-formada.yml` (`to=2026-10-1`),
  `resumen-pdf-fecha-inexistente.yml` (`from=2026-02-30`), `resumen-pdf-rango-invertido.yml` (400
  `VALIDATION_ERROR` en el campo de cada escenario, `content-type` JSON),
  `resumen-pdf-sin-credenciales.yml` y `resumen-pdf-con-basic.yml` (401 `UNAUTHENTICATED` en
  `authorization`, copiando `reporte-sin-credenciales.yml` y `reporte-con-basic.yml`). Un párrafo en
  `docs` de `bruno/reports/folder.yml`. Correr
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo reports`: los
  nuevos que esperan 200 o 400 fallan con 404 (todavía no hay endpoint).
- [x] 4.2 `puente/DatosDelResumenAdapter.java` (`@Component`, implementa `DatosDelResumenPort` con
  `TransactionReportPort` y `UserPort`; decisión 2): `transactions(usuario, desde, hasta, Set.of(),
  Set.of(), EnumSet.of(INCOME, EXPENSE))` y `get(usuario)` en `Mono.zip`; descarta lo que
  `reporte.scheduled(t)` marca; mapea `INCOME`→`INGRESO`, `EXPENSE`→`GASTO`, `accountName`,
  `amountBase`, `amount`, `currencyCode`; moneda base del reporte y `ZoneId.of(profile().timezone())`.
  Test `puente/DatosDelResumenAdapterTest` (mocks de los dos puertos): pide solo ingresos y gastos sin
  filtros para el usuario recibido; un programado no llega; mapeo de cada campo y de la zona; el error
  del core se propaga.
- [x] 4.3 `reportes/infrastructure/adapter/in/web/ReportePdfController.java` (`@RestController`,
  `@RequestMapping("/reports")`, `@AllArgsConstructor`, un solo campo `ReportePdfPort`):
  `@GetMapping("/summary/pdf") Mono<ResponseEntity<byte[]>> summary(@AuthenticationPrincipal Jwt jwt,
  @RequestParam(required = false) String from, @RequestParam(required = false) String to, Locale idioma)`
  con `DiaDelQuery.parse` dentro de `Mono.defer`, `UsuarioDelToken.de(jwt)`, `APPLICATION_PDF` y
  `ContentDisposition.attachment().filename(...)` (decisión 8). Test
  `reportes/infrastructure/adapter/in/web/ReportePdfControllerTest`
  (`@WebFluxTest(ReportePdfController.class)`, `@Import({SecurityConfig.class, JwtConfig.class,
  SesionSiempreAbierta.class})`, `@MockitoBean ReportePdfPort`, como `TransactionReportControllerTest`):
  200 con cuerpo, `application/pdf` y `Content-Disposition`; el `Locale` del token `en` llega al puerto;
  400 `VALIDATION_ERROR` sin `from`, sin `to`, con `to=2026-10-1` y con `from=2026-02-30` en su campo
  sin llamar al puerto; el error de rango invertido del puerto sale 400 en `from` y en JSON; 401 sin
  credencial y con el Basic.
- [x] 4.4 `ReglasDeArquitectura.modulosAislados`: `reportes` sin dependencias de `core`, `ia`,
  `telegram` ni `puente`, y `reportes` agregado a los prohibidos de `core`, `ia`, `telegram` y
  `compartido`. Verifica: `ArquitecturaTest` en verde.
- [x] 4.5 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo reports`
  en verde: los requests de 4.1 pasan.
- [x] 4.6 Documentación: `docs/api/reportes.md`, sección `GET /api/reports/summary/pdf` (parámetros,
  200 con las dos cabeceras y el contenido del PDF, aviso del rango vacío, errores, idioma, que
  transferencias y programados no entran) y su fila en `docs/api/contrato-api.md` (y la del índice de
  archivos, `/api/reports/*` ya lo cubre). `AGENTS.md`: fila `reportes/` en la tabla de módulos («Los
  PDF: plantillas de JasperReports y sus endpoints», importa `compartido`) y `reportes` en la fila de
  `puente/`. `docs/arquitectura.md`, *Módulos y puentes*: viñeta «**`reportes` con el core**
  (FIN-209)». Verifica: `grep -n "summary/pdf" docs/api/contrato-api.md docs/api/reportes.md`.
- [x] 4.7 `bruno-personal/reports/` (o la carpeta de reportes que tenga): un request
  `resumen-pdf-mes` con la misma ruta, parámetros y autenticación que `resumen-pdf-mes.yml`, sin
  ejecutarlo (apunta a Neon y está fuera de git).

## 5. Verificación

- [x] 5.1 `.\gradlew.bat build` en verde, con `ArquitecturaTest`, `TextosTraducidosTest`, BlockHound y
  la cobertura (85 % línea, 90 % rama): anotar los conteos reales.
- [x] 5.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde (salida 0,
  sin códigos 4, 5 ni 6): anotar los conteos reales.

## 6. Verificación manual (probador), con el grupo 5 en verde

- [x] 6.1 App de la rama en el 8081 contra la base local, como `dev@financeapp.local` (token con
  `.claude/scripts/token-dev.ps1`; nunca `prueba@`): descargar el resumen del mes en curso y el del mes
  anterior, abrir el PDF y comparar encabezado y bloques de categorías con
  `GET /api/reports/transactions` del mismo rango (totales por tipo, `totalsByCategory`, número de
  movimientos sin transferencias ni programados); revisar tildes, fechas, montos, nombres de cuenta y
  el monto en la moneda de la cuenta de un movimiento en USD si `dev@` lo tiene. Un rango vacío trae
  el aviso. En inglés: con `PATCH /api/users/me` `language=en`, un nuevo token, el PDF y el nombre
  `summary-…`; devolver `dev@` a `es` al terminar.
- [x] 6.2 La imagen (riesgo de la distroless, design.md): `docker build -f deployment/Dockerfile -t
  financeapp-bk:fin-209 .` y levantarla en el 8081 con `SPRING_PROFILES_ACTIVE=prod`, los secretos y
  `CORS_ALLOWED_ORIGINS` de `application-local.yaml` y R2DBC contra la base local por
  `host.docker.internal`; descargar el resumen del mes de `dev@` y comprobar que es un PDF que abre con
  el texto completo. Si falla por fuentes o librerías nativas, se reporta sin tocar la imagen.

## 7. Hallazgos de la verificación manual

Del reporte del probador del 30-10-2026. Al cerrarlos se repiten el grupo 5 y el 6.2, y del 6.1 la
revisión del detalle.

- [x] 7.1 `deployment/Dockerfile` (decisión 10): etapa intermedia sobre el Azure Linux de Microsoft
  (la misma versión de la que sale `jdk:25-distroless`) que instala `freetype` y lo que pida
  `libfontmanager.so`; la etapa final copia esas `.so` antes del `RUN` de entrenamiento AOT. Si
  hace falta un archivo nuevo en el contexto, se agrega al `.dockerignore`. `docs/despliegue.md`,
  *La imagen*: viñeta que explica por qué la distroless lleva esas librerías y cómo se comprueba.
  Verifica: `docker build -f deployment/Dockerfile -t financeapp-bk:fin-209 .` y, con el contenedor
  levantado como en 6.2, el resumen del mes de `dev@` responde 200 con un PDF y el log no trae
  `UnsatisfiedLinkError`. Si las librerías no enlazan, parar y reportarlo como bloqueo.
- [x] 7.2 `src/main/resources/reportes/resumen-general.jrxml`, tabla del detalle: anchos de columna
  y separación para que Fecha y Tipo no se peguen (`27/10/2026Gasto`, `Expens/e` en inglés),
  «Entretenimiento» no se parta a mitad de palabra en Categoría, la descripción no se pegue a la
  categoría y los nombres de cuenta como «Mastercard Oro» quepan en una línea si el ancho lo permite.
  Verifica: `ResumenJasperAdapterTest` en verde y el detalle renderizado a imagen en `es` y en `en`
  con un movimiento de cada caso.

## Workflow follow-up

- El grupo 6 lo corre el subagente `probador` después del 5 en verde.
- Archivar el change en la misma rama antes del PR.
