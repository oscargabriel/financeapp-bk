# Design

## Context

Ver `proposal.md` — *Why*. `AGENTS.md` tiene hoy diez secciones de primer y segundo nivel: la
introducción, *Repo público*, *Comandos*, *Arquitectura* (módulos, capas, base path, errores,
trazabilidad, configuración y arranque), *Tests* (con *Cobertura*), *Base de datos*, *Despliegue* y
*Flujo de trabajo*. Cita 33 claves. Una parte del detalle que mueve este change ya existe en
`docs/`: el porqué del `search_path` en `modelo-datos.md` (*Configuración de la aplicación*), el
caché AOT en `despliegue.md` (*La imagen*), la cuenta del pool en `despliegue.md` (*Escalado*), la
base de Neon y la demo en `despliegue.md` (*Base de datos (Neon)*) y el 401 visto desde el cliente en
`docs/api/generalidades.md`. Lo que ya está no se copia: la regla enlaza ahí.

## Goals / Non-Goals

**Goals:**

- Cada regla queda escrita una vez en `AGENTS.md`, en una o dos frases, con un enlace si el detalle
  vive en `docs/`.
- Un agente que solo lee `AGENTS.md` sigue sabiendo qué no puede hacer, aunque no sepa por qué.

**Non-Goals:**

- Reescribir los documentos de `docs/` que reciben el detalle: se agrega una sección y no se
  reordena lo que hay.
- Quitar las claves de `docs/`: ahí el porqué con su clave es justo lo que se busca.

## Decisions

### Qué cuenta como historia

Sale de `AGENTS.md`: la clave de la tarea, la fecha de una decisión, lo que pasó («dos requests
dejaron de correr sin aviso»), la medición que la justificó y la lista de quién consume algo hoy.
Se queda: la regla, la consecuencia de no seguirla si no es obvia («o el `COPY` falla», «o el
contexto revienta con `PlaceholderResolutionException`») y la causa técnica en media frase cuando sin
ella la regla parece arbitraria («porque el switch no admite un subtipo dominado»). Esa media frase
no es historia: es lo que permite aplicar la regla a un caso que no nombra.

Descartado: sacar todo porqué. Dejaría reglas como «el 401 no dice por qué falló» sin la razón que
evita que alguien lo «arregle».

### Dos documentos nuevos, y no repartir todo entre los que existen

El detalle de arquitectura (módulos, seguridad, configuración) y el de `verificar-bruno.ps1` no tienen
casa en `docs/`. `despliegue.md` (43k) trata el servicio, no la app. `modelo-datos.md` (46k) trata la
base. `verificaciones-manuales.md` trata pruebas a mano contra servicios reales, no el script.
Meterlos ahí haría crecer documentos que ya son largos con un tema que no es el suyo, y el próximo
que busque las cadenas de seguridad no las encontraría.

- `docs/arquitectura.md`: lo que hoy está en *Arquitectura* de `AGENTS.md` y no está ya en otro
  documento.
- `docs/verificacion.md`: `verificar-bruno.ps1` y `bru` suelto.

Lo de los datos locales sí tiene casa: `modelo-datos.md` ya tiene *Probar en local*, que explica
`test-data.sql` y `cargar-datos-local.sql`. Lo de la imagen va a *La imagen* de `despliegue.md`.

Descartado: un solo documento nuevo con todo lo que sale. Mezclaría la verificación con la
arquitectura, y un documento sin tema es el mismo problema que este change resuelve.

### `application-local.yaml` sale de `AGENTS.md`

La lista de claves del perfil local mide unos 1.700 caracteres y solo se lee al montar una máquina
o al agregar una clave. Va a `docs/arquitectura.md` (*Configuración local*), y `AGENTS.md` conserva la
regla: «una clave nueva del perfil local se agrega a esa lista y a `application-prod.yaml`».

### La regla nueva va en dos lugares

En `AGENTS.md`, *Flujo de trabajo*, porque es una regla del flujo y la lee quien no usa OpenSpec. En
`openspec/config.yaml`, `rules.design`, porque es donde un change decide dónde va su porqué. La
frase es la misma en los dos.

### Presupuesto por sección

El tope es 20.000. El objetivo es 19.000, con margen para la próxima regla:

| Sección | Hoy | Objetivo |
|---|---|---|
| Introducción y *Repo público* | 1,2k | 1,0k |
| *Comandos* (con la verificación) | 6,6k | 2,2k |
| *Arquitectura* — módulos | 3,9k | 2,4k |
| *Arquitectura* — capas | 3,0k | 2,6k |
| *Base path*, *Errores*, *Trazabilidad* | 4,3k | 2,6k |
| *Configuración y arranque* | 8,2k | 2,8k |
| *Tests* y *Cobertura* | 3,4k | 1,9k |
| *Base de datos* | 6,2k | 1,8k |
| *Despliegue* | 2,0k | 1,2k |
| *Flujo de trabajo* | 2,6k | 2,5k |

Los números de hoy son aproximados. El que cuenta es el total, `(Get-Content AGENTS.md -Raw).Length`.

## Inventario de reglas

Cada fila es una regla de `AGENTS.md` de hoy. *Después* dice dónde queda la regla y, si el detalle o
el porqué salen, a dónde van. «Se queda» quiere decir en `AGENTS.md`, en la misma sección y sin
clave. Las secciones de los documentos nuevos se nombran como van a quedar.

### Introducción y repo público

| # | Regla | Después |
|---|---|---|
| 1 | Stack: Java 25, Boot 4.1.1 WebFlux, R2DBC, PostgreSQL 18, Gradle con wrapper, hexagonal por módulo; producción en Neon y Cloud Run | Se queda |
| 2 | Repo público: no se versionan rutas locales, URLs o ids de producción, datos personales ni nombres de empleadores o clientes; los ejemplos usan valores ficticios; vale para OpenSpec y commits | Se queda |

### Comandos y verificación

| # | Regla | Después |
|---|---|---|
| 3 | Los comandos de Gradle (`build`, `test`, `bootRun` con `SPRING_PROFILES_ACTIVE=local`, `--tests`) y el `docker build` | Se quedan |
| 4 | No hay checkstyle ni linter: no prometer un paso de lint | Se queda |
| 5 | `verificar-bruno.ps1 -RecargarDatos` es la verificación contra la app real; se detiene si el puerto está ocupado o la base no es `localhost/financeapp` | Se queda el comando y la condición; el paso a paso a `docs/verificacion.md` (*Qué hace el script*) |
| 6 | Con otra app en el 8080, `-Puerto` levanta la de la rama en otro; las dos comparten base y `-RecargarDatos` solo recrea los usuarios del back; el script fija `SERVER_PORT` | Se queda el comando con `-Puerto`; el resto a `docs/verificacion.md` (*Otro puerto*) |
| 7 | El script arranca la app con los cuatro stubs (`ASISTENTE_`, `TASAS_`, `GOOGLE_`, `TELEGRAM_PROVEEDOR=stub`); contra una app levantada a mano sin ellos, `bruno/assistant/`, `exchange-rates/`, `auth-google/` y `telegram/` fallan; ningún stub existe con `prod` | Se queda en una frase; qué hace cada stub a `docs/verificacion.md` (*Los stubs*) |
| 8 | El script sale con código 5 si `bru` omitió algún request o no apareció el reporte; un archivo roto en cualquier carpeta hace fallar también una corrida con `-Objetivo` | Se queda la lista de códigos de salida en una línea; el porqué (el «Skipped» de `bru`) a `docs/verificacion.md` (*Códigos de salida*) |
| 9 | Después de la colección corre `check-saldos.sql`; con alguna cuenta descuadrada sale con código 4; se corre a mano tras un lote o un cambio de datos | Se queda en la línea de códigos y el comando de psql; el porqué (el trigger sin cobertura en Gradle) a `docs/verificacion.md` |
| 10 | Con la colección entera y `-RecargarDatos` corre `check-refresh-tokens.sql`, código 6; no corre con una carpeta ni sin recargar | Se queda en la línea de códigos; las condiciones y su porqué a `docs/verificacion.md` |
| 11 | `bru run` suelto desde `bruno/` contra una app propia; en otro puerto hay que sobrescribir `baseUrl` y `host` | A `docs/verificacion.md` (*`bru` suelto*), con los dos comandos; se queda la frase de las dos variables |
| 12 | Todo cambio de un endpoint que toque `bruno/` se replica en `bruno-personal/`, y un endpoint nuevo recibe su request | Se queda |
| 13 | Toda etapa cierra con Gradle y Bruno en verde; el request Bruno de un endpoint nuevo se escribe en el mismo ciclo TDD, antes del endpoint y fallando | Se queda |
| 14 | La estrategia es de dos capas: el SQL de las vistas, las metas y el corte de mes solo los verifica Bruno; una etapa solo con Gradle en verde no está verificada | Se queda |

### Arquitectura — módulos

| # | Regla | Después |
|---|---|---|
| 15 | Un solo proyecto de Gradle; los módulos son paquetes; tabla de qué tiene cada uno y qué puede importar | Se queda la tabla, sin claves; la lista de qué conecta cada puente a `docs/arquitectura.md` (*Módulos y puentes*) |
| 16 | El `main` queda en la raíz del paquete | Se queda |
| 17 | Un módulo de negocio no importa nada de otro: lo que necesita lo declara como puerto de salida propio y lo cumple un adaptador de `puente/`; es una convención que nada verifica y un import cruzado es error de revisión; los puentes solo traducen | Se queda; los puertos de cada puente a `docs/arquitectura.md` |
| 18 | El plan efectivo lo resuelve solo `ResolvePlanPort` del core; nadie copia la regla en SQL ni la calcula; el módulo que lo necesite lo pide con un puerto de salida y un adaptador de `puente/` | Se queda; quién lo consume hoy, `AccesoTotal` y `PlanDelBotPort` a `docs/arquitectura.md` (*El plan*) |
| 19 | `ia` lee con consultas propias que copian reglas del core (confirmados, corte en la zona, lo programado fuera, `in_currency`); al cambiar una en el core se cambia también ahí; `bruno/assistant/` detecta si se separan | Se queda |
| 20 | Un módulo nuevo: paquete con `domain/`, `application/`, `infrastructure/`, tests en el mismo paquete, puertos y puente para lo ajeno; los nombres de clase de los beans no se repiten entre módulos | Se queda |

### Arquitectura — capas

| # | Regla | Después |
|---|---|---|
| 21 | Tres paquetes por módulo; el dominio sin Spring salvo Reactor | Se queda |
| 22 | Un controlador depende de un solo puerto de entrada, `<Recurso>Port`, con una operación por endpoint, implementado por un solo `<Recurso>UseCase`; la lógica auxiliar son métodos privados; el caso de uso consume puertos de salida, que no se agrupan por controller | Se queda |
| 23 | Un caso de uso con lógica propia que usan otros casos de uso o adapters sigue aparte con su puerto | Se queda |
| 24 | Orden de un endpoint nuevo; en un controller sin migrar se sigue su patrón y migrar es tarea aparte; conviven los dos; los de un solo puerto no se fusionan ni se renombran | Se queda |
| 25 | Un endpoint que solo expone un enum del dominio lo lee sin puerto ni caso de uso | Se queda, sin la clave |
| 26 | Inyección por constructor con `@AllArgsConstructor` sobre `private final`; constructor explícito solo con `@Value`, al construir algo con la dependencia o con `@Qualifier` | Se queda |
| 27 | `Flux`/`Mono` en las firmas de los puertos es un acoplamiento aceptado | Se queda |

### Base path, errores, validación y trazabilidad

| # | Regla | Después |
|---|---|---|
| 28 | `base-path` es `/api`; los `@RequestMapping` no lo incluyen; tests, Bruno y clientes piden `/api/...` | Se queda |
| 29 | Todo error sale como `{"errors":[{code, description, field}]}` desde `WebExceptionHandler`, no `@ControllerAdvice`; un `case` nuevo va antes del `default` y de su supertipo | Se queda |
| 30 | El 401 de las cadenas lo escribe `UnauthenticatedEntryPoint`: un cambio de formato toca los dos; nunca dice por qué falló; `WWW-Authenticate` sale con el esquema pelado; una instancia por cadena, por eso no es `@Component` | Se queda en dos frases; el porqué del esquema pelado (el `error_description` de Spring) a `docs/arquitectura.md` (*El 401*) |
| 31 | Los códigos viven en `ErrorCodes`, en SCREAMING_SNAKE_CASE, por categoría | Se queda |
| 32 | Los controladores parsean a mano path y query params, porque la conversión de Spring sale como `JSON_PARSING_ERROR` | Se queda |
| 33 | La validación se lanza dentro de un `Flux.defer` | Se queda |
| 34 | Dónde va cada validación del cuerpo: anotaciones en el record de request (constraint de clase para reglas cruzadas, en `dto/validation/`, las de formato aceptan vacío), `@Valid @RequestBody`; lo que necesita la base y la normalización en el caso de uso; los Command no se validan; una lista lleva las constraints en el parámetro y sus errores salen con el índice; el orden de los errores no está garantizado | Se queda, más compacto y sin la clave |
| 35 | Un cuerpo `multipart/form-data` se recibe como `Flux<PartEvent>` y lo valida un lector propio en `adapter/in/web` | Se queda en una frase; el porqué (el lector de `FilePart` escribe en disco) a `docs/arquitectura.md` (*Multipart*) |
| 36 | `LoggingFilter` y `ReactorMdcHook` llevan el `requestId` al MDC; al tocar cualquiera, verificar que siga apareciendo en logs de `boundedElastic` | Se queda |

### Configuración y arranque

| # | Regla | Después |
|---|---|---|
| 37 | `application.yaml` es la configuración de Cloud Run; `application-local.yaml` sobrescribe lo de desarrollo; `application-prod.yaml` no se versiona, Cloud Run no lo lee y es copia del local con la conexión a Neon; una clave nueva del local se copia ahí | Se queda |
| 38 | El pool está dimensionado para Neon; si sube el máximo de instancias, se rehace la cuenta | Se queda en una frase con enlace a `docs/despliegue.md` (*Escalado*), que ya tiene la cuenta; esa sección deja de remitir a `AGENTS.md` |
| 39 | Los secretos y `CORS_ALLOWED_ORIGINS` se leen sin default, y la app no arranca sin ellos; un placeholder nuevo sin default se agrega como `-D` al `RUN` de entrenamiento del Dockerfile | Se queda la regla; la lista de variables a `docs/arquitectura.md` (*Configuración*) |
| 40 | `R2dbcCredentialsCheck` es lo que hace fallar `DB_USERNAME`/`DB_PASSWORD`: no se borra por parecer vacío | Se queda |
| 41 | `JWT_SECRET` mide 32 bytes o más y `TELEGRAM_WEBHOOK_SECRET` 32 a 256 de `A-Za-z0-9_-`: se comprueban al arrancar | Se queda en una frase |
| 42 | El esquema `finance` lo fija `R2dbcSearchPathConfig`, no la URL; su customizer reemplaza el mapa de opciones, así que otra opción de arranque va ahí | Se queda; el porqué ya está en `modelo-datos.md` (*Configuración de la aplicación*) |
| 43 | `spring.profiles.active` no tiene default: en local hay que definir `SPRING_PROFILES_ACTIVE=local`; la imagen trae `prod`; `CloudRunConfigTest` lo comprueba | Se queda |
| 44 | `DatabaseStartupCheck` está apagado en la suite: al tocarlo, a `PostgresHealthCheckAdapter` o a `startup.db-check.*`, se corre el procedimiento de `docs/verificaciones-manuales.md` | Se queda |
| 45 | El bean `Clock` se inyecta en vez de llamar a `YearMonth.now()` | Se queda |
| 46 | Tres cadenas y ninguna ruta pública: Basic en `@Order(0)`, el secreto del webhook en `@Order(1)`, JWT en `@Order(2)`, última; CSRF, CORS y `formLogin` salen de `comun(...)`; las reglas van sin `/api` | Se queda en tres frases; las rutas de cada cadena a `docs/arquitectura.md` (*Seguridad*) |
| 47 | Al tocar la seguridad se prueba que las otras credenciales no sirvan; `JwtSecurityIT` y `TelegramWebhookIT` avisan si un matcher se corre | Se queda; el precio aceptado de no tener ruta pública a `docs/arquitectura.md` |
| 48 | La clave de firma vive solo en `JwtConfig`, y `JwtTokenIssuerAdapter` recibe ese mismo bean | Se queda |
| 49 | El decoder consulta la base en cada request Bearer (`sv` y `SesionDelTokenPort`); los slices que importan `JwtConfig` y los `*IT` con `TokenMother` importan `SesionSiempreAbierta` | Se queda la consecuencia para los tests; por qué el puerto vive en `compartido` a `docs/arquitectura.md` |
| 50 | Preferir `@Value` sobre `Environment` | Se queda |
| 51 | `application-local.yaml` no se versiona ni tiene archivo de ejemplo; la lista de sus claves se mantiene al día | Se queda la regla; la lista a `docs/arquitectura.md` (*Configuración local*), junto con la nota de las copias viejas en `app/src/main/resources/` |

### Tests y cobertura

| # | Regla | Después |
|---|---|---|
| 52 | `*Test` unitarios o de slice, `*IT` de integración; un solo source set; ninguno necesita base ni Docker | Se queda |
| 53 | La persistencia no se prueba en la suite; no se vuelve a `@Testcontainers` sin cambiar la decisión | Se queda |
| 54 | Web con `RANDOM_PORT` y `WebTestClient`; reactivo con `StepVerifier`, no `block()`; Object Mother en `support` del módulo y lo común en `compartido/support/` | Se queda |
| 55 | Cada test en el paquete de la clase que prueba; un `*IT` en el paquete web del módulo | Se queda |
| 56 | `DiagnosticoDeFallos` envuelve la excepción de cada test que falla: se lee hasta el `Caused by` | Se queda |
| 57 | `src/test/resources/application.yaml` reemplaza al de `main`: toda propiedad nueva con `@Value` se replica ahí; su R2DBC apunta a `localhost:65535` a propósito y nada la sobrescribe | Se queda |
| 58 | `CloudRunConfigTest` lee el `application.yaml` de `main` del disco: ahí se prueba la configuración de Cloud Run | Se queda |
| 59 | Cobertura: 85 % de línea y 90 % de rama, globales; `test` mide y `build` falla; fuera quedan el `main` y los `*R2dbcAdapter`; los DTOs y la configuración cuentan; un `case` nuevo de `WebExceptionHandler` lleva su test | Se queda; la ruta del reporte y la nota del margen de rama se quedan en media frase |

### Base de datos

| # | Regla | Después |
|---|---|---|
| 60 | Sin Flyway ni `schema.sql` al arrancar, por decisión; cada cambio va en `schema.sql` y en un update de `update/`, y después se corre la comparación de esquemas | Se queda; el porqué ya está en `modelo-datos.md` |
| 61 | Un cambio en `schema.sql` o `seed.sql` no rompe la suite, rompe `bru run`; el escenario es `test-data.sql`, con fechas relativas | Se queda |
| 62 | Toda la base local se carga con `cargar-datos-local.sql` | Se queda el comando |
| 63 | Front, back y desarrollador comparten la base y se separan por usuario; cada script borra y recrea solo lo suyo | Se queda la regla; la tabla de usuarios por lado a `modelo-datos.md` (*Datos locales*) |
| 64 | Nadie entra como `prueba@` para probar a mano: para eso está `dev@` | Se queda |
| 65 | Las carpetas que modifican datos sembrados (`pending/`, `auth/`, `telegram/`, `affiliations/`, `shares/`, `affiliate-balances/`, `pending-batch/`, `pending-approve-batch/`, `shared-plan/`) solo pasan con `test-data.sql` recién cargado | Se queda la lista en una frase; el porqué de cada una a `modelo-datos.md` (*Datos locales*) |
| 66 | El alta solo acepta correos de `registration_allowlist`: un request de alta nuevo en `bruno/` usa `@bruno.local` | Se queda; qué admite cada script a `modelo-datos.md` |
| 67 | La demo (`demo@`, `dev@`, su contraseña, sus montos sin spec) y sus fechas, que no avanzan | A `modelo-datos.md` (*Datos locales*) |
| 68 | El front solo lee: recargar la demo está permitido; cuando cree datos, la recarga se acuerda antes | Se queda |
| 69 | Un update que modifique tablas reinicia los datos locales: se corre `cargar-datos-local.sql`, el encabezado lo dice y el PR lo destaca; en Neon no aplica | Se queda |
| 70 | `monthly-spending-fixture.sql` se conserva aunque no tenga uso | A `modelo-datos.md` (*Datos locales*) |
| 71 | En Neon no se carga el escenario de Bruno; van `schema.sql`, `seed.sql`, los updates y la demo de `demo@`; mientras la app siga en pruebas una promoción recrea el esquema; el encabezado del update dice si va antes o después del despliegue | Se queda en dos frases; el resto ya está en `despliegue.md` (*Base de datos (Neon)*) |

### Despliegue

| # | Regla | Después |
|---|---|---|
| 72 | Rama de trabajo `dev`, `main` es producción; Cloud Build despliega en cada push a `main` | Se queda, sin el nombre del servicio ni la fecha |
| 73 | El despliegue solo cambia la imagen: la configuración se cambia en el servicio y se anota en `docs/despliegue.md`; revertir es revertir el commit | Se queda |
| 74 | El contexto del build es la raíz; `.dockerignore` es una lista de lo permitido: un archivo nuevo fuera de ella se agrega ahí, o el `COPY` falla | Se queda; la lista a `despliegue.md` (*La imagen*) |
| 75 | La compilación corre `./gradlew build`: un test rojo o la cobertura baja no producen imagen | Se queda |
| 76 | La imagen es el Java de Microsoft, por decisión: no se cambia por tamaño; la distroless no tiene shell, se inspecciona con `docker export` | Se queda en una frase; el detalle a `despliegue.md` (*La imagen*) |
| 77 | El entrenamiento del caché AOT arranca la app sin base: un bean que se conecte durante el refresh rompe o cuelga el build | Se queda; el resto ya está en `despliegue.md` (*La imagen*) |

### Flujo de trabajo

| # | Regla | Después |
|---|---|---|
| 78 | Jira dice qué falta, `openspec/specs/` qué hace el sistema, `openspec/changes/` qué está en marcha y el porqué; las reglas de cada artefacto en `openspec/config.yaml` | Se queda |
| 79 | Las claves con prefijo `FA` del código y los changes archivados son del tablero de Notion, histórico de solo lectura | Se queda, sin la fecha |
| 80 | El ciclo de ocho pasos de una tarea | Se queda |
| 81 | Las specs crecen con los cambios; un change sin comportamiento lleva `skip_specs: true` | Se queda |
| 82 | Las decisiones de arquitectura que no son comportamiento van al `design.md` del change o a `docs/` | Se queda |
| 83 | **Nueva.** Un change no agrega historia a `AGENTS.md`: la regla va ahí y el porqué en su `design.md` | En *Flujo de trabajo* y en `rules.design` de `openspec/config.yaml` |

## Risks / Trade-offs

- [Una regla se pierde al compactar] → La implementación recorre el inventario fila por fila: cada
  una se busca en el `AGENTS.md` nuevo o en su destino antes de marcar el grupo.
- [El detalle que sale se lee menos] → Es lo buscado: se lee al tocar el área. La regla que se queda
  enlaza al documento, y el `context` de `openspec/config.yaml` dice que el detalle está en `docs/`.
- [Dos copias de lo mismo entre `AGENTS.md` y `docs/`] → El detalle se mueve, no se copia. Los
  grupos 1 a 3 lo escriben en `docs/`, y el grupo 4 reescribe `AGENTS.md` de una vez sin él. Entre
  medias, el detalle está en los dos lados, y el change no se entrega hasta cerrar el grupo 4.
- [El tope de 20.000 se vuelve a pasar] → La regla 83 frena la causa, y el objetivo de 19.000 deja
  margen.

## Migration Plan

No hay despliegue. Revertir es revertir el commit.
