# AGENTS.md

Guía del proyecto para cualquier agente de código. Lo propio de cada herramienta va en su regla
(`.claude/rules/claude-code.md`, `.agents/rules/antigravity.md`), y lo que solo importa al tocar un
área, en `.claude/rules/<tema>.md`, que carga sola con esos archivos. Aquí solo las reglas; el detalle
y el porqué están en `docs/`, enlazados desde cada una: se lee la sección enlazada al tocar el área.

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
| 8081 | Los agentes de este repo | `verificar-bruno.ps1`, que corrido por un agente (`CLAUDECODE=1` o `ANTIGRAVITY_AGENT=1`) usa el 8081 si no recibe `-Puerto`; y `servidores.ps1 -Levantar` / `-Detener` para el `probador` |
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

En `.claude/rules/errores.md`, que carga sola al tocar las excepciones de dominio, `adapter/in/web/`
o los `messages*.properties`.

### Trazabilidad

`LoggingFilter` mete un `requestId` en el Reactor Context y `ReactorMdcHook` lo copia al MDC en cada
evento, porque en WebFlux el MDC no cruza schedulers. Si tocas cualquiera de los dos, verifica que el
id siga apareciendo en logs que pasen por `boundedElastic`.

### Configuración y arranque

En `.claude/rules/configuracion.md`, que carga sola al tocar `src/main/resources/`, las carpetas
`config/` o `adapter/out/security/`.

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

En `.claude/rules/base-de-datos.md`, que carga sola al tocar `docs/database/`, los adapters de
persistencia o `bruno/`.
## Despliegue

En `.claude/rules/despliegue.md`, que carga sola al tocar `deployment/`, `.dockerignore`, los
workflows o `docs/despliegue.md`.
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

## Agentes

Las tareas se implementan con Claude Code o con Antigravity CLI, y **una tarea se completa entera con
el mismo agente**, para poder comparar las mediciones. Las piezas de Claude viven en `.claude/`; las de Antigravity se generan a partir de ellas en
`.agents/` y no se editan a mano, salvo `.agents/rules/antigravity.md` y las copias en
`.agents/rules/<tema>.md` de las reglas por área (al editar `.claude/rules/<tema>.md`, se actualiza
también su copia en `.agents/rules/` en el mismo commit). Los scripts viven en `.claude/scripts/` y
todos los agentes los llaman por esa ruta. Cómo se lanza cada pieza (skills, subagentes, edición,
segundo plano, modelos) está en `.claude/rules/claude-code.md` para Claude y en
`.agents/rules/antigravity.md` para Antigravity.
