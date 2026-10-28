# Design

## Context

Ver `proposal.md` - Why. Estado que comprobó la propuesta (28-10-2026):

- Ningún archivo de `core`, `ia` o `telegram` importa otro de los tres; `compartido` no importa
  ninguno ni `puente`. Ninguna clase de `*/domain/` importa `org.springframework`, y ninguna de
  `*/application/` importa `org.springframework.http` ni `org.springframework.web`.
- Los 17 controllers (`@RestController`) tienen como campos de instancia un port de `domain/port/in`
  cada uno, salvo:
  - `TransactionController`: `TransactionPort`, `DescribeSharingPort` y `Clock`.
  - `TransactionReportController`: `TransactionReportPort` y `DescribeSharingPort`.
  - `PendingApprovalController`: `PendingApprovalPort`, `DescribeSharingPort`, `Clock` y
    `TextoDeErrorPort` (port de **salida** de `compartido`).
  - `AssistantController`: `AssistantPort` y un `int` de `@Value("${asistente.max-imagenes}")`.
- `Clock` llega a `TransactionResponseAssembler.responder`, que arma cada `TransactionResponse` con
  `clock.instant()`. `TextoDeErrorPort` lo usa `FailedApprovalResponse.from`: los errores de cada
  pendiente que no se aprobó salen dentro de un 200 y no pasan por `WebExceptionHandler`.
- Ni ArchUnit ni BlockHound están en el BOM de Spring Boot 4.1.1. Las últimas versiones en Maven
  Central son `com.tngtech.archunit:archunit:1.5.1` y `io.projectreactor.tools:blockhound` y
  `blockhound-junit-platform` `1.0.18.RELEASE`; OSV no reporta vulnerabilidades para ninguna.
- `src/test/resources/junit-platform.properties` activa la autodetección de extensiones de Jupiter,
  por la que se registra `DiagnosticoDeFallos`.
- El tope del lote de aprobación es el `@Size(min = 1, max = 100)` de `PendingBatchRequest`, el
  mismo cuerpo del rechazo en lote. El issue lo atribuye a los `collectList()` de
  `TransactionR2dbcAdapter`, pero esos están en `saveAll`, que la aprobación no usa: lo que el lote
  junta en memoria está en `PendingApprovalUseCase.approveBatch` (`collectMap` de
  `findByIdsAndUser`, `collect(toSet())` de `confirmPendingIn`) y el adapter manda los ids como un
  solo arreglo en `ANY(:ids)`. FIN-68, que fijó el 100, no dejó escrito el porqué; el comentario
  describe lo que el tope protege hoy.

## Goals / Non-Goals

**Goals:**

- Cada regla se ve fallar contra un ejemplo que la viola antes de correrla sobre el código real.
- Una excepción a una regla es una línea del test con su motivo, no un `ignore` sin explicar.

**Non-Goals:**

- Que el test sea la fuente de las reglas: sigue siéndolo `AGENTS.md`; el test solo las verifica.

## Decisions

### ArchUnit como biblioteca dentro de un test de Jupiter

`ArquitecturaTest`, un test de Jupiter en el paquete raíz `com.oscargabriel.financeapp` (junto a
`FinanceappBkApplicationTests`), importa las clases de `main` con `ClassFileImporter` y
`ImportOption.DoNotIncludeTests`, y comprueba cada regla con `regla.check(clases)`. Las reglas viven
en `ReglasDeArquitectura`, al lado, como métodos estáticos que reciben el paquete raíz: el mismo
método se aplica a `com.oscargabriel.financeapp` y a los ejemplos.

Descartado: `archunit-junit5` con `@AnalyzeClasses` y campos `@ArchTest`. Corre en su propio motor
de JUnit Platform, que no aplica las extensiones de Jupiter (`DiagnosticoDeFallos`), y no deja probar
la misma regla contra otro conjunto de clases, que es como se ve fallar. La dependencia es
`com.tngtech.archunit:archunit` sola.

### Ejemplos fuera del paquete de la aplicación

Las clases que violan cada regla van en `src/test/java/com/oscargabriel/ejemplos/arquitectura/`, con
la misma forma de módulos y capas (`core/domain/…`, `ia/…`, `puente/…`). Fuera de
`com.oscargabriel.financeapp` para que el escaneo de componentes de los `@SpringBootTest` no levante
sus `@RestController`. No son tests: no llevan `*Test` ni métodos de prueba.

Descartado: ejemplos dentro de `com.oscargabriel.financeapp…`, que el contexto de Spring de cada
`*IT` registraría como beans.

### Qué cuenta como dependencia de un controller

Un controller es una clase con `@RestController`. Sus dependencias son sus campos de instancia (los
`static` como `TOPE_LOTE` o `CORREO` no cuentan): con `@AllArgsConstructor`, o el constructor
explícito que admite `AGENTS.md`, cada campo es lo que se inyecta. Cada campo tiene que ser:

- un tipo de un paquete `..domain.port.in..`, o
- uno de los permitidos, cada uno con su motivo en un mapa del test:
  - `DescribeSharingPort`: transversal, decisión del epic del 26-10-2026; no cuenta para el máximo.
  - `Clock`: la respuesta de un movimiento se arma con el instante actual, y `AGENTS.md` pide
    inyectar el `Clock`.
  - `TextoDeErrorPort`: el 200 del lote de aprobación lleva los errores de cada pendiente no
    aprobado, que no pasan por `WebExceptionHandler`, en el idioma de la petición.
  - un primitivo: un valor de configuración con `@Value`, que `AGENTS.md` admite en
    `infrastructure/`.

Y entre los campos de `..domain.port.in..` que no son transversales, uno como máximo.

El permiso va por tipo, no por par controller-tipo: el motivo es del tipo, y un segundo controller
que necesite el `Clock` tendría el mismo. Descartado contar los parámetros del constructor: el
resultado es el mismo con la convención de `AGENTS.md`, y los campos son lo que ArchUnit expone
directo.

### Las reglas de módulos y capas

- Módulos: las clases de `<raíz>.core..` no dependen de `<raíz>.ia..`, `<raíz>.telegram..` ni
  `<raíz>.puente..`, y lo mismo para `ia` y `telegram`; las de `<raíz>.compartido..` no dependen de
  ninguno de los cuatro. `puente` puede depender de todos.
- Capas: `<raíz>..domain..` no depende de `org.springframework..`; `<raíz>..application..` no
  depende de `org.springframework.http..` ni de `org.springframework.web..`.

ArchUnit cuenta como dependencia también anotaciones, tipos de parámetros y nombres calificados sin
import, no solo los `import`: si una regla encuentra una violación que el `grep` de la propuesta no
vio, se para y se dice en el chat antes de agregar una excepción.

### BlockHound en toda la suite

`blockhound-junit-platform` registra un `TestExecutionListener` que instala BlockHound al empezar
la corrida, para todos los tests. El task `test` agrega
`-XX:+AllowRedefinitionToAddDeleteMethods` (BlockHound la necesita desde JDK 13) y
`-XX:+EnableDynamicAgentLoading` (ByteBuddy se adjunta en caliente, que JDK 21+ advierte).
`BlockHoundTest` prueba que bloquear en `Schedulers.parallel()` termina en `BlockingOperationError`.

Si la suite completa encuentra llamadas bloqueantes:

- Las del framework, de logging o del propio test se permiten en `BloqueosPermitidos`, una
  `BlockHoundIntegration` de `compartido/support/` registrada en
  `META-INF/services/reactor.blockhound.integration.BlockHoundIntegration`, con un comentario de
  motivo por cada `allowBlockingCallsInside`. Si no hace falta ninguna, la clase no se crea.
- Una de código de producción también se permite ahí, con la clave del issue nuevo que la corrige
  (fuera de alcance, ver `proposal.md`).

Descartado: instalar BlockHound solo en tests elegidos con `BlockHound.install()`. Las llamadas
bloqueantes que importan aparecen en los `*IT`, por el camino de Netty, no en tests escritos para
buscarlas.

Si con JDK 25 no se instala (el agente no se adjunta, o la redefinición falla), se quitan sus
dependencias y `jvmArgs`, se borra `BlockHoundTest` y se dice con el error en las notas de
implementación de FIN-185.

### El nombre del validador

`TransactionBatchValidator` → `ValidacionDelLote`, con `git mv`. Valida el lote del alta y lo
convierte en borradores; sus vecinos con ese papel se llaman `ReglasDelAlta`, `PartesDelAlta` y
`ReferenciasDelUsuario`. Descartado `LoteDelAlta`: nombra el dato, no lo que hace la clase.

## Risks / Trade-offs

- [Riesgo ítem 5: dependencias nuevas de `build.gradle`] La imagen se construye corriendo
  `./gradlew build` en Linux; si BlockHound o ArchUnit fallan ahí y no en Windows, `main` no
  despliega. → La verificación corre también `docker build`, que ejecuta la suite con el JDK de la
  imagen.
- [Una llamada que bloquea solo en Linux, como `SecureRandom` leyendo `/dev/urandom` en
  `UUID.randomUUID()`] → La misma corrida de `docker build` la encontraría; se permite con su motivo.
- [El agente de JaCoCo y el de BlockHound sobre las mismas clases] → La cobertura se compara con la
  línea base del grupo 1; si baja sin que cambie código, se investiga antes de seguir.
- [Versiones fijas fuera del BOM] → Quedan en `build.gradle` con un comentario de por qué no las
  gestiona el BOM; subirlas es manual.
