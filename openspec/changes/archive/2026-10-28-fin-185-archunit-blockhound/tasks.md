# Tasks

Rutas relativas a `src/main/java/com/oscargabriel/financeapp/` (`main/`) y
`src/test/java/com/oscargabriel/` (`test/`).

## 1. Línea base

- [x] 1.1 En la rama, antes del primer cambio, correr `.\gradlew.bat build` y anotar aquí el total
  de tests, fallos y omitidos, y la cobertura de línea y de rama de
  `build/reports/jacoco/test/html/index.html`; verificación: los números quedan escritos en esta
  casilla. **Línea base (28-10-2026, `build` en verde, tareas UP-TO-DATE; conteos de los XML de
  `build/test-results/test`): 2297 tests, 0 fallos, 0 errores, 0 omitidos; cobertura de línea 99 %
  (4273 de 4306) y de rama 93 % (1797 de 1918).**

## 2. Reglas de ArchUnit

Skills: ninguna (tests y herramientas, sin código de producción).

- [x] 2.1 `build.gradle`: agregar `testImplementation 'com.tngtech.archunit:archunit:1.5.1'` con un
  comentario de una línea: versión fija porque el BOM de Spring Boot no la gestiona. Verificación:
  `.\gradlew.bat compileTestJava` en verde
- [x] 2.2 Crear los ejemplos en `test/ejemplos/arquitectura/` (paquete
  `com.oscargabriel.ejemplos.arquitectura`, fuera del de la aplicación: ver design.md):
  - `ia/domain/port/in/EjemploIaPort` (interfaz) y `core/application/usecase/CoreQueUsaIa`, que lo
    tiene como campo: viola módulos.
  - `puente/PuenteQueUsaCoreEIa`, con campos de `core` y de `ia`: no viola.
  - `compartido/CompartidoQueUsaCore`, con un campo de `core`: viola módulos.
  - `core/domain/model/DominioConSpring`, con un campo `org.springframework.http.HttpStatus`: viola
    capas.
  - `core/application/usecase/AplicacionConWeb`, con un campo
    `org.springframework.web.server.ServerWebExchange`: viola capas.
  - `core/domain/port/in/EjemploPort` y `OtroEjemploPort` (interfaces); en
    `core/infrastructure/adapter/in/web/`: `ControllerConUnPort` (`EjemploPort` y
    `DescribeSharingPort` real, más un `static final int`: no viola), `ControllerConDosPorts`
    (`EjemploPort` y `OtroEjemploPort`: viola) y `ControllerConAdapter` (`EjemploPort` y un campo de
    la clase `CoreQueUsaIa`: viola). Los tres con `@RestController`.
  Verificación: compilan con la tarea 2.3
- [x] 2.3 Crear `test/financeapp/ReglasDeArquitectura.java` con tres métodos estáticos que reciben
  el paquete raíz y devuelven un `ArchRule`: `modulosAislados(raiz)`, `capasSinSpringWeb(raiz)` y
  `controllersConUnPort(raiz)`, con las reglas de design.md (*Las reglas de módulos y capas* y *Qué
  cuenta como dependencia de un controller*). `controllersConUnPort` es un `ArchCondition<JavaClass>`
  propio sobre los campos no `static` de las clases con `@RestController`, y lleva el mapa
  `PERMITIDOS` (`DescribeSharingPort`, `Clock`, `TextoDeErrorPort`) con el motivo de cada uno como
  valor, más los primitivos; el mensaje de una violación nombra el controller, el campo y su tipo.
  Crear antes `test/financeapp/ArquitecturaTest.java` con:
  - `@Nested Ejemplos`: importa `com.oscargabriel.ejemplos.arquitectura` con `ClassFileImporter` y
    comprueba que cada regla lanza `AssertionError` con el nombre de la clase que viola
    (`CoreQueUsaIa`, `CompartidoQueUsaCore`, `DominioConSpring`, `AplicacionConWeb`,
    `ControllerConDosPorts`, `ControllerConAdapter`) y no el de las que no violan
    (`PuenteQueUsaCoreEIa`, `ControllerConUnPort`). Las reglas se aplican a `ejemplos.arquitectura`
    con `allowEmptyShould(true)` donde un ejemplo no tenga la capa.
  - Un test por regla que la corre sobre `com.oscargabriel.financeapp` importado con
    `ImportOption.DoNotIncludeTests` y pasa.
  Verificación: `.\gradlew.bat test --tests "*ArquitecturaTest*"`, primero rojo por las reglas sin
  implementar (`UnsupportedOperationException` o regla vacía), después verde. Si una regla sobre el
  código real encuentra una violación que la propuesta no vio, parar y decirlo en el chat antes de
  tocar `PERMITIDOS`

## 3. BlockHound

Skills: ninguna (tests y herramientas, sin código de producción).

- [x] 3.1 `build.gradle`: agregar `testImplementation 'io.projectreactor.tools:blockhound:1.0.18.RELEASE'`
  con el mismo comentario de versión fija que ArchUnit. Crear `test/financeapp/compartido/support/BlockHoundTest.java`:
  `Mono.fromCallable(() -> { Thread.sleep(1); return 1; }).subscribeOn(Schedulers.parallel())` con
  `StepVerifier` que espera un error `BlockingOperationError`, y un segundo caso que hace lo mismo en
  `Schedulers.boundedElastic()` y termina bien. Verificación: `.\gradlew.bat test --tests "*BlockHoundTest*"`
  rojo en el primer caso porque BlockHound no está instalado (el `Mono` emite 1)
- [x] 3.2 `build.gradle`: agregar `testRuntimeOnly 'io.projectreactor.tools:blockhound-junit-platform:1.0.18.RELEASE'`
  y, en `tasks.named('test')`, `jvmArgs '-XX:+AllowRedefinitionToAddDeleteMethods', '-XX:+EnableDynamicAgentLoading'`
  con un comentario de por qué cada una. Verificación: `BlockHoundTest` en verde. Si BlockHound no se
  instala con JDK 25, aplicar la salida de design.md (*BlockHound en toda la suite*): quitar lo de 3.1
  y 3.2, anotar el error aquí y seguir con el grupo 4
- [x] 3.3 Correr `.\gradlew.bat test` y, por cada test que falle con `BlockingOperationError`, leer
  el stack hasta la llamada bloqueante: si es del framework, de logging o del propio test, permitirla
  en `test/financeapp/compartido/support/BloqueosPermitidos.java` (`BlockHoundIntegration`,
  registrada en `src/test/resources/META-INF/services/reactor.blockhound.integration.BlockHoundIntegration`)
  con un `allowBlockingCallsInside` y su motivo en comentario; si es de código de `main/`, parar y
  decirlo en el chat (es un descubrimiento, paso 10). Si no hay ninguna, no crear la clase.
  Verificación: `.\gradlew.bat test` con los mismos tests que la línea base más los nuevos, 0 fallos.
  Resultado: una sola llamada permitida, `ResourceBundleMessageSource.loadBundle` (carga en frío de
  `messages*.properties` desde `UnauthenticatedEntryPoint` en el hilo de Netty, una vez por JVM),
  en `BloqueosPermitidos`; la corrección en producción es FIN-198, y al cerrarla se quita la
  línea. 2305 tests, 0 fallos

## 4. Nombre y comentarios

Skills: ninguna (tests y herramientas; el renombre sigue la regla de nombres del epic).

- [x] 4.1 `git mv main/core/application/usecase/TransactionBatchValidator.java main/core/application/usecase/ValidacionDelLote.java`
  y renombrar la clase y su constructor; en `CreateTransactionsUseCase` (líneas 102 y 133:
  `new TransactionBatchValidator(...)` y `TransactionBatchValidator::uuid`) usar el nombre nuevo.
  Verificación: `grep -rn TransactionBatchValidator src` sin resultados y
  `.\gradlew.bat test --tests "*CreateTransactionsUseCaseTest*"` en verde
- [x] 4.2 Comentario sobre el `.block()` de `DatabaseStartupCheck.afterSingletonsInstantiated`
  (`main/core/infrastructure/config/startup/`): corre en el hilo del refresh del contexto, no en uno
  de Reactor, y el arranque tiene que esperar la respuesta antes de que Netty abra el puerto; no se
  ejerce en la suite (`startup.db-check.enabled` apagado). Comentario sobre el
  `@Size(min = 1, max = 100)` de `PendingBatchRequest` (`main/core/infrastructure/adapter/in/web/dto/`):
  aprobar y rechazar en lote juntan el lote entero en memoria en el caso de uso
  (`PendingApprovalUseCase.approveBatch`: `collectMap` de `findByIdsAndUser` y `collect(toSet())` de
  `confirmPendingIn`) y lo mandan como un solo arreglo a `ANY(:ids)`; el tope los acota. Verificación:
  `.\gradlew.bat compileJava` en verde (solo comentarios)

## 5. Verificación

- [x] 5.1 `.\gradlew.bat build` en verde: anotar total de tests, fallos, omitidos y cobertura de línea
  y de rama, y compararla con la línea base de 1.1 (si baja sin cambio de código, ver design.md,
  *Risks*). **28-10-2026: 2305 tests (2297 de la línea base más 8 nuevos), 0 fallos, 0 omitidos;
  cobertura de línea 99,23 % y de rama 93,69 %, sin bajar respecto de 1.1.**
- [x] 5.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde: anotar
  requests, tests y asserts. **28-10-2026, con `-Puerto 8081`: 1260/1260 requests, 801/801 tests,
  2517/2517 asserts; saldos y refresh tokens sin hallazgos.**
- [x] 5.3 Riesgo ítem 5: `docker build -f deployment/Dockerfile -t financeapp-bk .` desde la raíz en
  verde, que corre la suite con ArchUnit y BlockHound en Linux con el JDK de la imagen. Si falla por
  una llamada que solo bloquea en Linux, aplicar 3.3 y repetir.
  **28-10-2026, primer `docker build`: 2305 tests, 152 fallos.** Causa (suite en contenedor
  `jdk:25-ubuntu`): `SecureRandom` usa `NativePRNG`, que lee `/dev/urandom` con
  `FileInputStream#readBytes`, y BlockHound lo marca en el hilo de Netty; en Windows no bloquea.
  Dos llamadas: (1) `MimeTypeUtils.generateMultipartBoundary`, del `WebTestClient` de
  `AssistantControllerTest` (framework, en el test): permitida en `BloqueosPermitidos`; (2)
  `LoggingFilter.filter` (`main/`, línea 30, `UUID.randomUUID()` para el `requestId`): **no
  permitida** por el aplicador, es de `main/`: la corrige FIN-199 y, como pide la propuesta, se
  permite en `BloqueosPermitidos` hasta entonces. Con solo (1) permitida, la suite en
  Linux da 2305 tests y 120 fallos, todos `BlockingOperationError` desde `LoggingFilter.filter`
  (el número varía entre corridas, 120 a 154, según el hilo). Con (2) permitida solo en una copia
  de exploración del contenedor, 2305 tests y 0 fallos: no hay más llamadas. Windows: 2305/0.
  **Segundo `docker build`, con (1) y (2) permitidas: `gradlew build` BUILD SUCCESSFUL (suite y
  cobertura) e imagen construida.**
