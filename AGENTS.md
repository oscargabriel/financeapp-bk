# AGENTS.md

Guía del proyecto para cualquier agente de código. Lo propio de una herramienta va en su carpeta
(`.claude/rules/` para Claude Code). Aquí solo las reglas; el detalle y el porqué están en `docs/`,
enlazados desde cada una: se lee la sección enlazada al tocar el área.

Backend de finanzas personales. Java 25 + Spring Boot 4.1.1 (WebFlux), R2DBC contra PostgreSQL 18,
Gradle 9.7.1 con wrapper, hexagonal dentro de cada módulo. Producción: Neon y Cloud Run.

## Repo público

No se versionan rutas locales de la máquina, URLs o identificadores de producción, datos personales
reales ni nombres de empleadores, clientes u otros proyectos. Los ejemplos y los datos de prueba usan
valores ficticios (`ana@correo.com`, `+573001234567`, `<servicio>.run.app`); los reales viven en los
secretos del servicio, en variables de entorno o en archivos ignorados. Vale también para los
documentos de OpenSpec y los mensajes de commit.

## Comandos

Shell habitual: PowerShell 7. En Git Bash, `./gradlew` equivalente.

```powershell
.\gradlew.bat build                 # compila, corre la suite y exige el umbral de cobertura
.\gradlew.bat test                  # solo tests — no necesita Docker ni base
$env:SPRING_PROFILES_ACTIVE = 'local'; .\gradlew.bat bootRun   # sin perfil no arranca
.\gradlew.bat test --tests "*MonthlySpendingIT.devuelve401*"   # un método; también una clase o un paquete
docker build -f deployment/Dockerfile -t financeapp-bk .       # la imagen, desde la raíz
```

**No hay checkstyle ni linter**: la verificación es la suite más la colección Bruno; no prometas un
paso de lint que no existe.

**Verificación contra la app real.** Se detiene si el puerto está ocupado o si la base resuelta no es
`localhost/financeapp`; si no, levanta la app de la rama, recarga `test-data.sql`, corre la colección,
comprueba los saldos y la apaga:

```powershell
pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos
pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Puerto 8083   # el suyo ocupado: uno libre fuera de la tabla de Puertos
```

- Arranca la app con `ASISTENTE_`, `TASAS_`, `GOOGLE_` y `TELEGRAM_PROVEEDOR=stub`: contra una app
  levantada a mano sin ellos fallan `bruno/assistant/`, `exchange-rates/`, `auth-google/` y
  `telegram/`. Ningún stub existe con el perfil `prod`.
- Sale con código **4** (`check-saldos.sql` lista una cuenta descuadrada), **5** (`bru` omitió algún
  request o no dejó reporte; cuenta un archivo roto en cualquier carpeta, aun con `-Objetivo`) o
  **6** (`check-refresh-tokens.sql`), aunque Bruno haya pasado. `check-saldos.sql` también se corre
  a mano tras un lote: `psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f docs/database/check-saldos.sql`.
- `bru run . -r --env local` desde `bruno/` depura un request suelto contra una app tuya; en otro
  puerto se sobrescriben **las dos** variables, `baseUrl` y `host`.

Los comandos de `bru` y el porqué de cada código: [docs/verificacion.md](docs/verificacion.md).

**Puertos.** Cada quien que levanta la app tiene el suyo, para no chocar con el usuario ni entre
sesiones. Un agente no usa ni cierra lo que esté en un puerto ajeno:

| Puerto | De quién | Cómo se levanta |
|---|---|---|
| 8080 y 4200 | El usuario (IntelliJ, `bootRun` o `ng serve` a mano) | A mano; ningún agente los usa |
| 8081 | Los agentes de este repo | `verificar-bruno.ps1`, que corrido por un agente (`CLAUDECODE=1`) usa el 8081 si no recibe `-Puerto`; y `servidores.ps1 -Levantar` / `-Detener` para el `probador` |
| 8082 y 4201 | El `probador` de financeapp-fr | Su `servidores.ps1`, con el back desde el worktree `../financeapp-bk-probador` en `origin/dev`, nunca desde este working tree |

`servidores.ps1` anota el PID que escucha en `build/servidores/estado.json` y `-Detener` cierra
solo ese: los agentes no tienen permiso para `taskkill` ni `Stop-Process`. Los registros viejos de
`docs/verificaciones-manuales.md` que levantan la app en el 8082 se corren ahora en el 8081.

`bruno-personal/` es una segunda colección, **ignorada por git**, para el uso real contra Neon; no
tiene tests. **Todo cambio de un endpoint que toque `bruno/` se replica también ahí** (ruta, cuerpo,
autenticación), y el endpoint nuevo recibe su request: el PR no lo muestra.

La colección tiene una carpeta por recurso del API, con su `folder.yml`. Los archivos van en
kebab-case y sin espacios, y el nombre legible en `info.name`. Solo se modelan endpoints que ya
existen.

Toda etapa cierra con Gradle **y** Bruno en verde. El request Bruno de un endpoint nuevo se escribe en
el mismo ciclo TDD que los tests JUnit, antes del endpoint y fallando. El SQL de las vistas, el
cálculo de las metas y el corte de mes por zona horaria solo los verifica Bruno: una etapa que cierre
solo con Gradle no está verificada.

## Arquitectura

Detalle y porqué: [docs/arquitectura.md](docs/arquitectura.md).

### Módulos

Un solo proyecto de Gradle y un solo `src/main/resources`. Los módulos son paquetes bajo
`src/main/java/com/oscargabriel/financeapp/`; el `main` (`FinanceappBkApplication`) queda en la raíz.

| Paquete | Qué tiene | Puede importar |
|---|---|---|
| `core/` | Finanzas: todo lo que atiende al front | `compartido` |
| `ia/` | El asistente: modelo de lenguaje, sus lecturas y su endpoint | `compartido` |
| `telegram/` | El bot: el webhook y el cliente de la Bot API | `compartido` |
| `reportes/` | Los PDF: plantillas de JasperReports y sus endpoints | `compartido` |
| `compartido/` | Errores, las tres cadenas de seguridad, trazabilidad, `Clock`, conexión R2DBC, los formatos de fecha y número del usuario | nada |
| `puente/` | Adaptadores entre `ia`, `telegram`, `reportes` y `core` | `core`, `ia`, `telegram`, `reportes` |

Un módulo de negocio **no importa nada de otro**: lo que necesita lo declara como puerto de salida
propio, y el adaptador que lo cumple, llamando a un puerto de entrada del otro, vive en `puente/`
([Módulos y puentes](docs/arquitectura.md#módulos-y-puentes)). **`ArquitecturaTest` lo hace
cumplir** con las reglas de `ReglasDeArquitectura`: los módulos, `domain/` sin Spring y
`application/` sin su capa web, un port de entrada por controller, con los tipos admitidos en
`PERMITIDOS`, y que el `PasswordEncoder` solo lo use el adapter del hasher (y la configuración que
declara el bean). Nombra los módulos uno por uno: un módulo nuevo se agrega ahí. Los puentes solo
traducen; una decisión es de un módulo.

**El plan efectivo (`FREE`, `COURTESY` o `PAID`) lo resuelve solo `ResolvePlanPort` del core.**
Nadie copia la regla en SQL ni la calcula; el módulo que lo necesite lo pide con un puerto de salida
y un adaptador de `puente/` ([El plan](docs/arquitectura.md#el-plan)).

`ia` lee con consultas propias (`Asistente*R2dbcAdapter`) que **copian reglas del core**: solo
movimientos confirmados, corte de días en la zona del usuario, lo programado fuera, el cupo disponible
de la tarjeta y la conversión con `finance.in_currency`. Al cambiar una en el core se cambia también
ahí (`bruno/assistant/` detecta si se separan).

Un módulo nuevo es un paquete `com.oscargabriel.financeapp.<modulo>` con `domain/`, `application/` e
`infrastructure/` y tests en el mismo paquete; lo ajeno va por puerto y puente. Los nombres de clase
de los beans no se repiten entre módulos (Spring los registra por nombre simple).

### Capas dentro de cada módulo

```
domain/          model, port/in, port/out, exceptions   ← sin Spring (salvo Reactor)
application/     usecase, config                         ← implementa port/in, usa port/out
infrastructure/  adapter/in/web, adapter/out/persistence, config
```

Un controlador depende de **un solo puerto de entrada**, nunca de la clase del caso de uso: se llama
como el recurso más `Port` y tiene una operación por endpoint (`AccountController` → `AccountPort`:
`list`, `create`, `update`, `delete`). Lo implementa un solo caso de uso (`AccountUseCase`,
`@Service`), con la lógica auxiliar en métodos privados. El caso de uso consume **puertos de salida**
(`AccountRepositoryPort`, `AccountQueryPort`), que no se agrupan por controller.

Un caso de uso con lógica propia que usan otros casos de uso o adapters sigue aparte, con su puerto
(`ResolveExchangeRatePort`, `CatchUpSeriesPort`): el del controller lo consume, no lo absorbe.

Un endpoint nuevo toca, en este orden, la operación del puerto, el caso de uso y el controlador; el
puerto de salida y su adapter van antes solo si hace falta una consulta que no existe. En un
controller que todavía tiene un puerto por operación, el endpoint sigue ese patrón: migrarlo es una
tarea aparte, y mezclar los dos patrones lo dejaría a medias; mientras dure, conviven. Los controllers de un solo puerto
(`MonthlySpendingController` → `GetMonthlySpendingPort`) no se fusionan ni se renombran. Un endpoint
que solo expone un enum del dominio (`GET /api/catalogs/account-types`) lo lee sin puerto ni caso de
uso.

Los beans inyectan por constructor con `@AllArgsConstructor` sobre campos `private final`; el
constructor explícito solo con un `@Value`, un `@Qualifier` o algo que se construye con la
dependencia (`TransactionalOperator.create(txManager)`). `Flux`/`Mono` en las firmas de los puertos
del dominio es un acoplamiento aceptado.

La configuración que lee `application/` llega como un record `@ConfigurationProperties` con
`@Validated` en `application/config/` del módulo, uno por clase que lo consume, y la clase lo recibe
por su `@AllArgsConstructor`; `@Value` queda para `infrastructure/`.

### Base path

`spring.webflux.base-path` vale `/api`. Los `@RequestMapping` **no** lo incluyen, pero los tests,
Bruno y los clientes piden `/api/...`: es la fuente número uno de 404 confusos.

### Errores

Todos salen como `{"errors":[{code, description, field}]}`, producido por `WebExceptionHandler`
(`@ControllerAdvice` es servlet-only y aquí no aplica). Un tipo de excepción nuevo es un `case` en su
switch de patrones, **siempre antes del `default` y de su supertipo**: el switch no admite un subtipo
dominado. Los códigos viven en `ErrorCodes`, en SCREAMING_SNAKE_CASE por categoría.
Un texto de error es una clave `error.…` con su línea en `messages.properties` y
`messages_en.properties`; el dominio no arma frases, las resuelve `WebExceptionHandler` en el idioma de
la petición ([Idioma](docs/arquitectura.md#idioma)).

**El 401 de las cadenas de seguridad** lo escribe `UnauthenticatedEntryPoint`: si cambias el formato
de error, toca los dos. Nunca dice por qué falló la autenticación (el motivo va al log) y
`WWW-Authenticate` sale como el esquema pelado, sin `realm`; hay una instancia por cadena, por eso no
es un `@Component` ([El 401](docs/arquitectura.md#el-401)).

- **Los controladores parsean a mano** los path y query params (UUID, `YearMonth`): la conversión
  fallida de Spring sale como `JSON_PARSING_ERROR` sobre el body, engañoso para un parámetro de ruta.
- **La validación se lanza dentro de un `Flux.defer`**, para que un rango inválido sea una señal de
  error del Flux y no una excepción al ensamblar la cadena.
- **Validación de un cuerpo.** Lo que se decide mirando solo el cuerpo (formato y reglas cruzadas) va
  como anotaciones en el record de request de `adapter/in/web/dto/`: Bean Validation, o una
  constraint de clase si cruza campos (`@CamposDeCredito`), con cada error sobre su campo. Las propias
  viven en `dto/validation/` y las de formato aceptan vacío. El controlador recibe
  `@Valid @RequestBody`. Lo que necesita la base y la normalización (`trim`, `toLowerCase`) van en el
  caso de uso; los Command no se validan. Una lista como cuerpo lleva las constraints en el parámetro
  (`List<@NotNull @Valid …>`) y sus errores llegan con el índice (`[3].amount`). El orden de los
  errores no está garantizado: los tests comparan por contenido.
- Un cuerpo `multipart/form-data` se recibe como `Flux<PartEvent>`, sin `@Valid`: lo valida un lector
  propio en `adapter/in/web` ([Multipart](docs/arquitectura.md#multipart)).

### Trazabilidad

`LoggingFilter` mete un `requestId` en el Reactor Context y `ReactorMdcHook` lo copia al MDC en cada
evento, porque en WebFlux el MDC no cruza schedulers. Si tocas cualquiera de los dos, verifica que el
id siga apareciendo en logs que pasen por `boundedElastic`.

### Configuración y arranque

Detalle y porqué: [docs/arquitectura.md](docs/arquitectura.md#configuración).

- **`application.yaml` es la configuración de Cloud Run**: la imagen solo lleva ese archivo y lo que
  el servicio necesite va ahí. `application-local.yaml` sobrescribe lo de desarrollo.
  `application-prod.yaml` no se versiona, **Cloud Run nunca lo lee** y es una copia del local con la
  conexión R2DBC a Neon; una clave nueva del local se copia también ahí.
- El pool está dimensionado para Neon: si sube el máximo de instancias, se rehace la cuenta de
  [Escalado](docs/despliegue.md#escalado), y se revisa el límite de intentos del login, que cuenta
  por instancia y en memoria.
- Los secretos y `CORS_ALLOWED_ORIGINS` se leen **sin default** y la app no arranca sin ellos. Un
  placeholder nuevo sin default se agrega también como `-D` al `RUN` de entrenamiento de
  `deployment/Dockerfile`, o el `docker build` falla. `R2dbcCredentialsCheck` hace fallar en el acto a
  `DB_USERNAME` y `DB_PASSWORD`: no lo borres por parecer vacío. `JWT_SECRET` mide 32 bytes o más y
  `TELEGRAM_WEBHOOK_SECRET`, 32 a 256 de `A-Za-z0-9_-`. `BASIC_USERNAME` y `BASIC_PASSWORD` no
  pueden quedar en blanco: la app no arranca.
- **El esquema `finance` lo fija `R2dbcSearchPathConfig`, no la URL**, y su customizer **reemplaza el
  mapa de opciones completo**: otra opción de arranque de Postgres va ahí, o se pierde
  ([por qué](docs/database/modelo-datos.md#configuración-de-la-aplicación)).
- `spring.profiles.active` es `${SPRING_PROFILES_ACTIVE}` **sin default**: en local se define
  `SPRING_PROFILES_ACTIVE=local`; la imagen trae `prod`. `CloudRunConfigTest` lo comprueba.
- `DatabaseStartupCheck` está apagado en la suite: al tocarlo, o tocar `PostgresHealthCheckAdapter` o
  `startup.db-check.*`, se corre [docs/verificaciones-manuales.md](docs/verificaciones-manuales.md).
- Se inyecta el `Clock` (`ClockConfig`) en vez de llamar a `YearMonth.now()`, y se prefiere `@Value`
  sobre inyectar `Environment`.
- **Tres cadenas y ninguna ruta pública**: Basic en `@Order(0)` (`/auth/*` y `/status`), el secreto
  del webhook de Telegram en `@Order(1)` y JWT en `@Order(2)`, última. CSRF, CORS y `formLogin` salen
  de `comun(...)`; las reglas van **sin** `/api` ([Seguridad](docs/arquitectura.md#seguridad)). Al
  tocarlas se prueba que las otras credenciales **no** sirvan: `JwtSecurityIT` y `TelegramWebhookIT`
  avisan si un matcher se corre.
- **BCrypt es solo para las contraseñas de los usuarios y siempre por `PasswordHasherPort`**, que es
  reactivo y lo saca del event loop: nadie inyecta el `PasswordEncoder` fuera de su adapter. La
  credencial Basic y el secreto de Telegram se comparan en tiempo constante
  (`AutenticacionBasic`, `AutenticacionDelWebhook`), sin `UserDetailsService`.
- **La clave de firma vive solo en `JwtConfig`**; `JwtTokenIssuerAdapter` recibe ese mismo bean. El
  decoder consulta la base en cada request Bearer (claims `sv` y `sid`, y `SesionDelTokenPort`),
  así que los slices que importan `JwtConfig` y los `*IT` que firman con `TokenMother` importan
  `SesionSiempreAbierta`.
- `application-local.yaml` no se versiona ni tiene archivo de ejemplo: sus claves están en
  [Configuración local](docs/arquitectura.md#configuración-local), y **esa lista se actualiza** al
  agregar una.

## Tests

`*Test` son unitarios o de slice, `*IT` de integración. **No hay source set aparte** y ninguno
necesita base ni Docker.

- Persistencia: no se prueba en la suite; los adapters R2DBC los verifica `bruno/`. No vuelvas a
  `@Testcontainers` sin cambiar esa decisión.
- Web con servidor real: `@SpringBootTest(webEnvironment = RANDOM_PORT)` + `WebTestClient`. Reactivo:
  `StepVerifier`, no `block()`.
- Datos de prueba: Object Mother en el paquete `support` de cada módulo; lo que usan varios
  (`TokenMother`, `BasicMother`, `RelojFijo`, `Violaciones`) está en `compartido/support/`.
- Cada test va en el paquete de la clase que prueba; un `*IT`, en el paquete web del módulo.
- `DiagnosticoDeFallos` envuelve la excepción de cada test que falla en un `AssertionError`: léelo
  hasta el `Caused by`.
- BlockHound corre en toda la suite: una llamada bloqueante en un hilo de Reactor sale como 500 o
  `BlockingOperationError`. Las permitidas, cada una con su motivo, están en `BloqueosPermitidos`.
  `SecureRandom` solo bloquea en Linux (lee `/dev/urandom`): pasa en Windows y falla en el CI o en
  el `docker build`.
- `src/test/resources/application.yaml` **reemplaza por completo** al de `main`: toda propiedad nueva
  con `@Value` o en un record `@ConfigurationProperties` se replica ahí o el contexto revienta con
  `PlaceholderResolutionException`. Su R2DBC apunta a `localhost:65535` a propósito y nada la
  sobrescribe: un test que hable con la base falla por diseño.
- `CloudRunConfigTest` lee del disco el `application.yaml` de `main`: ahí se prueba la configuración
  de Cloud Run.

**Cobertura.** JaCoCo exige **85 % de línea y 90 % de rama**, globales: `gradlew test` mide y deja el
reporte en `build/reports/jacoco/test/html/index.html`, y **`gradlew build` es el que falla**. Quedan
fuera `FinanceappBkApplication` y los `*R2dbcAdapter`; los DTOs y la configuración sí cuentan. La rama
tiene menos margen: una clase nueva con muchas ramas sin test la rompe. Un `case` nuevo de
`WebExceptionHandler` lleva su test.

## Base de datos

No hay Flyway ni `schema.sql` en el arranque: el esquema se crea a mano desde `docs/database/`.
**Es una decisión, no una pendiente** ([por qué](docs/database/modelo-datos.md#por-qué-no-hay-flyway)).
Su precio es el doble apunte: cada cambio va en `schema.sql` **y** como update en
`docs/database/update/`, y después se corre la comparación de esquemas de ese documento. **Un cambio
en `schema.sql` o `seed.sql` no rompe la suite: rompe `bru run`.** El escenario de la colección es
`docs/database/test-data.sql`, con fechas relativas al mes en curso. Toda la base local se carga con:

```powershell
psql -U postgres -d financeapp -f docs/database/cargar-datos-local.sql
```

Front, back y desarrollador comparten la base local y se separan por usuario; cada script borra y
recrea solo lo suyo ([Datos locales](docs/database/modelo-datos.md#datos-locales)). **Nadie entra como
`prueba@` para probar a mano**: le cambiaría los totales a la colección. Para eso está `dev@`.

Las carpetas de `bruno/` que modifican datos sembrados (`pending/`, `auth/`, `telegram/`,
`affiliations/`, `shares/`, `affiliate-balances/`, `pending-batch/`, `pending-approve-batch/`,
`pending-installments/`, `shared-plan/`) **solo pasan con `test-data.sql` recién cargado**; `-RecargarDatos` lo hace. Las que
afilian o comparten entran con usuarios sembrados, no registran los suyos. El alta solo acepta los
correos de `registration_allowlist`: un request de alta nuevo en `bruno/` usa `@bruno.local`, o
recibe 403.

El front **por ahora solo lee**, así que recargar la demo está permitido; cuando empiece a crear o
modificar datos, la recarga se acuerda antes. **Un `update/` que modifique tablas reinicia los datos
locales**: se corre `cargar-datos-local.sql`, el encabezado del update lo dice y el PR lo destaca.
En Neon no aplica.

**En Neon no se carga el escenario de Bruno y la base no se recrea**: cada promoción aplica los
`update/` pendientes, con un snapshot antes, y sus datos se conservan. Por eso un `update/` se
escribe pensando en las filas que ya existen. Su encabezado dice si va antes o después del despliegue
de su app. Procedimiento: [docs/despliegue.md](docs/despliegue.md#base-de-datos-neon).

## Despliegue

Rama de trabajo `dev`; **`main` es producción**: cada push a `main` dispara Cloud Build, que construye
con `deployment/Dockerfile` y despliega ([docs/despliegue.md](docs/despliegue.md)). **El despliegue
solo cambia la imagen**: variables, secretos y escalado viven en el servicio, y un cambio de
configuración se hace allí y se anota en `docs/despliegue.md`. Revertir es revertir el commit en
`main`. Cada PR a `dev` y `main` corre `./gradlew build` en GitHub Actions, sin secretos ni base;
Bruno sigue corriéndose en local.

- El contexto del build es la **raíz**. El `.dockerignore` es una lista de lo permitido: un archivo
  nuevo que el build necesite fuera de ella se agrega ahí, o el `COPY` falla
  ([La imagen](docs/despliegue.md#la-imagen)).
- La compilación corre `./gradlew build`: un test rojo o la cobertura bajo el umbral no producen
  imagen.
- La imagen usa el Java de Microsoft, por decisión: no la cambies por tamaño. La distroless **no
  tiene shell**; se inspecciona con `docker export`.
- El caché AOT se entrena arrancando la app sin base: un bean que se conecte durante el refresh rompe
  o cuelga el build.

## Flujo de trabajo: spec-driven con OpenSpec

| Dónde | Responde |
|---|---|
| Proyecto `FIN` de Jira (issues `FIN-n`) | Qué falta, con qué prioridad y en qué estado |
| `openspec/specs/` | Qué hace el sistema **hoy**, por capacidad |
| `openspec/changes/` y `archive/` | Qué cambio está en marcha, y el porqué de cada uno ya hecho |

Las reglas de cada artefacto están en `openspec/config.yaml`. Las claves `FA-n` del código y de los
changes archivados son del tablero de Notion, histórico de solo lectura.

1. La tarea sale del tablero; un encargo suelto se registra primero como issue. El tablero es
   compartido con el front: aquí solo se toman issues con componente `Backend`. Cada tarea cuelga de
   un epic (decisiones, fuera de alcance y orden de las tareas), que se lee junto con ella, se
   mantiene desde la raíz `1-finanzas` y aquí no se edita.
2. Rama `feature/fin-<n>-<slug>` desde `dev`.
3. Change `fin-<n>-<slug>` desde la tarea y su epic: proposal, delta de spec con escenarios, design si
   aplica, tasks. **Lo que se aclare conversando se escribe ahí**: un alcance dicho solo en el chat no
   existe para el siguiente que lea.
4. Revisión humana de la propuesta. Sin aprobación no se escribe código.
5. Implementar con TDD (el test primero, fallando por la razón correcta) y marcar cada casilla de
   `tasks.md`.
6. Verificar: `gradlew build` y `bru run`, los dos en verde.
7. Archivar el change **en la misma rama**: el PR lleva juntos el código, la spec y el change archivado.
8. PR a `dev`, merge inmediato, y la tarea pasa a `Por revisar` con la evidencia.

Lo que el usuario reporte de una tarea en `Por revisar`, si está en su resultado, se corrige en esa
misma tarea y sin el paso 4: el reporte es el pedido, y cada síntoma suyo termina en una casilla de
`tasks.md`. Si admite más de una lectura o trae varios síntomas, se reproduce y se hace una sola
pregunta antes de escribir el change. La tarea pasa a `Listo` cuando el usuario la valida.

Las specs crecen con los cambios: no se escriben de lo que no se toca. Un change que no altera
comportamiento (refactor, herramientas, documentación) lleva `skip_specs: true` en su
`.openspec.yaml`. Las decisiones de arquitectura que no son comportamiento van en el `design.md` del
change o en `docs/`.

Un change no agrega historia a `AGENTS.md`: la regla va ahí y el porqué en su `design.md`.

## Cómo se lanza cada pieza según el agente

Las tareas se implementan con Claude Code o con Codex, y **una tarea se completa entera con el mismo
agente**, para poder comparar las mediciones. Las piezas de Claude viven en `.claude/`. Las de Codex
se generan a partir de ellas y no se editan a mano: `.agents/skills/` copia `.claude/skills/`, y
`.codex/agents/<x>.toml` sale de `.claude/agents/<x>.md`. Los scripts se quedan en `.claude/scripts/`
y los dos agentes los llaman por esa ruta.

| Pieza | Claude Code | Codex |
|---|---|---|
| Skill | `.claude/skills/<s>/`, se carga con `Skill` | `.agents/skills/<s>/`, se carga leyendo su `SKILL.md` o con `$<s>` |
| Subagente (`aplicador`, `probador`, `verificador`) | `Agent` con `subagent_type: <x>` y el prompt | La sesión lanza el agente `<x>` con `fork_turns: "none"` y el prompt completo (*Subagentes y sandbox en Codex*, abajo) |
| `verificar` | El frontmatter la corre sola en `verificador` | La sesión lanza `verificador` con el pedido de seguir la skill |
| Comandos de OpenSpec | `/opsx:<x>` | Skill `openspec-<x>` (`$openspec-<x>`) |
| Leer y editar | `Read`, `Glob`, `Edit`, `Write` | Lectura por la shell y edición con `apply_patch`, que vale donde una skill dice `Edit` o `Write` |
| Segundo plano | `run_in_background` de la shell; se cierra con `TaskStop` | Un comando de la herramienta de comandos que sigue corriendo; se cierra desde esa misma herramienta |
| Scratchpad | La carpeta scratchpad de la sesión | `$env:TEMP/fin-<n>/`, fuera del repo |
| MCP `atlassian` sin autenticar | `/mcp` | `codex mcp login atlassian` |
| Modelos | Opus en la sesión, Sonnet en `aplicador` y `probador`, Haiku en `verificador` | `gpt-6.2-sol` en la sesión, en `aplicador` y en `probador`; `gpt-6.1-terra` en `verificador`. La sesión lo toma de `~/.codex/config.toml`, y el hook `SessionStart` (`modelo-codex.ps1`) avisa si arranca con otro |

`guardia.ps1` es el hook `PreToolUse` de los dos: en `.claude/settings.json` y en
`.codex/config.toml`. En Codex la edición llega como un patch y la guardia revisa las rutas y el
contenido que agrega. Los hooks de Codex no son un cierre completo, porque algunas herramientas no
pasan por ellos: la guardia corta un error por accidente, no una evasión. La primera sesión de Codex
en el repo pide confiar el proyecto (sin eso no carga `.codex/config.toml`, con sus MCP y sus hooks)
y aprobar los hooks en `/hooks`; cada uno se vuelve a aprobar cuando cambia su entrada en
`.codex/config.toml`.

### Subagentes y sandbox en Codex

Sale de FIN-293 y FIN-303, las primeras tareas hechas con Codex.

- **Una tarea de Codex a la vez**, mientras dure la comparación con Claude. Dos en paralelo
  agotaron la ventana de 5 horas del cupo, dejaron las sesiones paradas casi dos horas y se
  repartieron las aprobaciones del usuario.
- **Contexto.** `aplicador`, `verificador` y `probador` se lanzan con `fork_turns: "none"` y el
  prompt completo que llevan en Claude: el change, el rango y la línea «Skills:». Con el valor por
  defecto nacen con todo el historial de la sesión.
- **Espera.** La sesión espera con `wait_agent` y `timeout_ms: 3600000`, el máximo y también el
  valor por defecto de `~/.codex/config.toml`: vuelve en cuanto el subagente termina o escribe. No
  usa `list_agents` ni `send_message` mientras el subagente trabaja. En FIN-293, unas 100 esperas de
  55 s fueron cerca del 40 % de las llamadas al modelo de la sesión; en FIN-302 hubo 34 de 60 s.
- **Comandos largos.** `gradlew build`, Bruno (`verificar-bruno.ps1`), `entregar.ps1` y cualquier
  comando de más de un minuto se lanzan con `yield_time_ms: 30000`, el máximo en Windows. Cada
  `write_stdin` de seguimiento va sin caracteres y con `yield_time_ms: 300000`, el máximo de una
  consulta vacía, que vuelve antes si el comando termina. Cada consulta relee todo el contexto: en
  FIN-302 el verificador siguió el build y Bruno con unas 75 consultas de 1 s, casi todo su costo.
  Los agentes de `.codex/agents/` llevan la misma regla al final de sus instrucciones.
- **Si un subagente falla o no responde**, la sesión para y le dice al usuario qué pasó. No hace su
  trabajo: en las dos tareas lo hizo, con todo su contexto encima.
- **Sandbox.** Un `CreateProcessAsUserW failed: 5` es un fallo al arrancar el sandbox, no un
  permiso negado: el mismo comando se reintenta una vez dentro del sandbox, y si vuelve a fallar es
  un bloqueo que se reporta. Solo se pide escalar (`require_escalated`) lo que escribe fuera de las
  raíces escribibles o necesita algo que el sandbox no da; una lectura no se escala nunca. Tras el
  primer fallo, las dos sesiones pidieron escalar hasta para leer, 31 y 43 veces, cada una con
  aprobación del usuario.
- **Sandbox `elevated` y PowerShell sin MSIX.** Hacen falta las dos cosas:
  - `~/.codex/config.toml` lleva `[windows] sandbox = "elevated"`. Los comandos corren con las
    cuentas locales `CodexSandboxOffline` y `CodexSandboxOnline`, que se crean una vez con
    `codex sandbox setup --elevated --current-user` desde una terminal de administrador y se quitan
    con `codex sandbox uninstall`, también como administrador. Con `unelevated`, pwsh no podía
    pasar a una tubería ni capturar la salida de un programa nativo
    (`Access to the path '\\.\pipe\LOCAL\dotnet_…' is denied`): en FIN-302 fallaron así `git`,
    `rg`, `gradlew.bat` y `psql`, y con ellos `verificar-bruno.ps1` y `entregar.ps1`.
  - PowerShell 7 instalado desde el ZIP oficial en `C:\Program Files\PowerShell\7`, primero en el
    PATH de máquina y sin el paquete Appx. El sandbox no puede lanzar un `pwsh` MSIX (Store o
    winget, que para 7.7 solo trae MSIX): `CreateProcessAsUserW` falla con «Acceso denegado» en
    todos los comandos. Se actualiza a mano: `winget upgrade Microsoft.PowerShell` reinstala el
    MSIX.

  Para comprobar las dos,
  `codex sandbox -P :workspace -- pwsh -NoProfile -Command "git --version | Select-Object -First 1"`
  debe mostrar la versión de git.
- **HTTPS por SChannel.** Dentro del sandbox, en cualquiera de los dos modos, el TLS de Windows no
  consigue credenciales (`SEC_E_NO_CREDENTIALS`). Le pasa a lo que usa SChannel: `Invoke-RestMethod`
  falla con «Authentication failed, see inner exception», y `curl.exe` y `git` por HTTPS fallan en
  `AcquireCredentialsHandle`. Por eso `jira.ps1` y `entregar.ps1`, que lo llama, se piden escalados
  desde el primer intento, sin probarlos antes dentro. Es la excepción a «se reintenta una vez
  dentro», porque el fallo es seguro. Ese error no es una credencial mala ni motivo para pasar al
  MCP de Atlassian (`jira-falla.md` de `tareas-jira`).
- **Puertos y procesos.** Dentro del sandbox, `Get-NetTCPConnection` y `Get-CimInstance` dan
  «Access denied». En la prueba de humo con `elevated`, `verificar-bruno.ps1` no vio la app que había
  arrancado, no corrió ningún request y dejó Java escuchando en el 8081. Ahora `verificar-bruno.ps1`
  y `servidores.ps1` buscan quién escucha con `netstat`, que sí funciona dentro, así que
  `verificar-bruno.ps1` corre dentro. `servidores.ps1` sigue necesitando CIM para reconocer sus
  servidores por la línea de comando: se pide escalado desde el primer intento, como `jira.ps1`.
