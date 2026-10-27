# Tasks

Sin código: no hay ciclo TDD. Cada tarea se verifica con el comando o la búsqueda que nombra. Los
números entre corchetes son las filas del inventario de `design.md`. Ningún grupo nombra skills de
dominio: no tocan nada de la tabla de `tareas-jira`.

El detalle se **mueve**: el texto de `AGENTS.md` que va a `docs/` se pasa con sus claves y su porqué,
redactado como prosa del documento que lo recibe, sin perder nada. Antes de agregar algo a un
documento existente, `grep -n` del concepto en ese documento: si ya está, no se repite.

## 1. `docs/verificacion.md`

- [x] 1.1 Crear `docs/verificacion.md` con un solo Write: un `# Verificación contra la app real` que
  diga en una frase para qué está y enlace a `AGENTS.md` (*Comandos*), y las secciones
  `## Qué hace el script` [5], `## Otro puerto` [6], `## Los stubs` [7] (los cuatro, con lo que
  entrega cada uno, incluidos `stub-jpeg` y `stub-ogg`), `## Códigos de salida` [8, 9, 10] (una
  tabla código → causa → porqué, con el «Skipped» de `bru`, el reporte
  `build/verificar-bruno/bru-resultados.json`, el trigger de saldos y las condiciones de
  `check-refresh-tokens.sql`) y `## bru suelto` [11] (los dos comandos de `bru run` y la regla de
  `host` y `baseUrl`). La fuente es la sección *Comandos* de `AGENTS.md`, desde «Verificación
  contra la app real» hasta «no los verifica nada más». Verificación: cada uno de esos
  párrafos tiene su contenido en el documento nuevo (leer los dos lado a lado), y
  `Select-String -Path docs/verificacion.md -Pattern 'código 4|código 5|código 6|SERVER_PORT|stub-ogg|baseUrl'`
  encuentra las seis.

## 2. `docs/arquitectura.md`

- [x] 2.1 Crear `docs/arquitectura.md` con un solo Write: `# Arquitectura`, una frase que diga que
  las reglas están en `AGENTS.md` y aquí el detalle y el porqué, y estas secciones, con el texto de
  *Arquitectura* y de *Configuración y arranque* de `AGENTS.md`:
  - `## Módulos y puentes` [15, 17]: qué puertos declara cada módulo y qué adapter de `puente/` los
    cumple (`AsistenteDelBotPort`, `GruposDelBotPort`, `TelegramUnlinkPort`), con sus claves, y que
    la convención se decidió sin verificación en FA-149 frente a los subproyectos de FA-148.
  - `## El plan` [18]: quién consume `ResolvePlanPort` hoy, el 403 de `AccesoTotal`,
    `PlanDelBotPort` y `PlanDelBotAdapter`, y que el pago de la etapa 2 escribirá el mismo campo.
  - `## El 401` [30]: por qué el esquema pelado (el `error_description` del entry point de Spring) y
    por qué el motivo va al log. Enlazar a `docs/api/generalidades.md` (*El 401*) para lo que ve el
    cliente, sin repetirlo.
  - `## Multipart` [35]: por qué `Flux<PartEvent>` y `LectorDeMensajeMultipart`.
  - `## Seguridad` [46, 47, 49]: las rutas de cada una de las tres cadenas, la comparación en tiempo
    constante de `AutenticacionDelWebhook`, el precio aceptado de no tener ruta pública, y por qué
    `SesionDelTokenPort` vive en `compartido` y lo implementa `SesionDelTokenR2dbcAdapter`.
  - `## Configuración` [39]: la lista de variables que se leen sin default, y que `DB_USERNAME` y
    `DB_PASSWORD` los enlaza el binder de Boot y pasan como texto literal sin `R2dbcCredentialsCheck`.
  - `## Configuración local` [51]: el bloque yaml de las claves de `application-local.yaml`, tal
    cual está en `AGENTS.md`, con la nota de que no hay archivo de ejemplo y por qué, y la de las
    copias viejas en `app/src/main/resources/`. Este bloque pasa a ser el que se actualiza al
    agregar una clave.
  Verificación:
  `Select-String -Path docs/arquitectura.md -Pattern 'TelegramUnlinkPort|AccesoTotal|error_description|PartEvent|AutenticacionDelWebhook|SesionDelTokenR2dbcAdapter|TELEGRAM_WEBHOOK_SECRET|webhook-secret'`
  encuentra las ocho.

## 3. `docs/database/modelo-datos.md` y `docs/despliegue.md`

- [x] 3.1 En `docs/database/modelo-datos.md`, agregar `### Datos locales` dentro de
  `## Probar en local`, antes de `### Reiniciar el estado`, con [63, 65, 66, 67, 70] de la sección
  *Base de datos* de `AGENTS.md`: la tabla de usuarios por lado, cada carpeta de `bruno/` que exige
  la recarga y por qué, qué admite la lista de cada script (`@bruno.local`,
  `invitado@financeapp.local`, `@front.local`, los teléfonos de los `telegram*@`), la demo (los dos
  usuarios, la contraseña, unos 30 movimientos por mes en doce meses, montos sin spec, fechas que no
  avanzan) y el fixture sin uso. Lo que esa sección ya dice de `test-data.sql` y
  `cargar-datos-local.sql` no se repite. Verificación:
  `Select-String -Path docs/database/modelo-datos.md -Pattern '### Datos locales|shared-plan|monthly-spending-fixture|telegram\*@'`
  encuentra las cuatro.
- [x] 3.2 En `docs/despliegue.md`, *La imagen*: agregar la lista de lo permitido de `.dockerignore`
  (`gradlew`, `gradle/`, `build.gradle`, `settings.gradle`, `src/`, y que excluye los dos yaml sin
  versionar) [74] y la imagen de Microsoft (`jdk:25-ubuntu` para compilar, `jdk:25-distroless` para
  correr, el usuario `app`, `docker export` para inspeccionarla, y que no se cambia por Temurin
  por tamaño) [76]. En *Escalado*, cambiar «aquí, en `application.yaml` y en `AGENTS.md`» por
  «aquí y en `application.yaml`» [38]. Verificación:
  `Select-String -Path docs/despliegue.md -Pattern 'dockerignore|distroless|docker export|AGENTS\.md'`
  encuentra las tres primeras y ninguna línea con `AGENTS.md`.

## 4. `AGENTS.md` y `openspec/config.yaml`

- [x] 4.1 Reescribir `AGENTS.md` con un solo Write, con las mismas secciones y en el mismo orden,
  siguiendo el inventario de `design.md` fila por fila: lo que dice «Se queda» queda en una o dos
  frases y sin clave, y lo que va a `docs/` sale con un enlace relativo desde la regla
  (`[docs/arquitectura.md](docs/arquitectura.md#seguridad)`). La sección *Flujo de trabajo* se
  conserva con ese nombre, porque `tareas-jira` la cita. Las claves genéricas (`FIN-n`,
  `fin-<n>-<slug>`) se quedan; las concretas, no. Verificación:
  `(Get-Content AGENTS.md -Raw).Length` da 20000 o menos (objetivo, 19000), y
  `Select-String -Path AGENTS.md -Pattern '\b(FA|FIN)-\d+'` no devuelve nada.
- [x] 4.2 Agregar a *Flujo de trabajo* de `AGENTS.md` la regla [83]: «Un change no agrega historia a
  `AGENTS.md`: la regla va ahí y el porqué en su `design.md`». Y en `openspec/config.yaml`:
  - en `rules.design`, la misma frase como regla nueva;
  - en `context`, cambiar «La guía completa —arquitectura, errores, validación, configuración,
    pruebas y despliegue— está en AGENTS.md» por una frase que diga que las reglas están en
    `AGENTS.md` y el detalle en `docs/`, enlazado desde ellas, y que se lee la sección enlazada al
    tocar el área.
  Verificación: `openspec validate fin-90-agents-sin-historia` en verde, y
  `Select-String -Path AGENTS.md, openspec/config.yaml -Pattern 'no agrega historia'` encuentra una
  línea en cada archivo.
- [x] 4.3 Recorrer las 83 filas del inventario de `design.md` y comprobar cada una en el `AGENTS.md`
  nuevo o en su destino. Una regla que no aparece se repone antes de marcar. Verificación: la
  respuesta lista las filas que hubo que reponer, o dice que no hubo ninguna.
- [x] 4.4 Comprobar que existen las rutas y los enlaces de `AGENTS.md`:
  ```powershell
  $t = Get-Content AGENTS.md -Raw
  $rutas = @([regex]::Matches($t, '\]\(([^)#\s]+)') | ForEach-Object { $_.Groups[1].Value }) +
           @([regex]::Matches($t, '`((?:docs|src|bruno|deployment|openspec|\.claude)/[^`\s*<>]+)`') | ForEach-Object { $_.Groups[1].Value })
  $rutas | Sort-Object -Unique | Where-Object { -not (Test-Path $_) }
  ```
  Verificación: no devuelve nada. Una ruta con comodín o con un marcador (`<modulo>`) se comprueba
  a mano. Las anclas de los enlaces (`#seguridad`) se comprueban contra los encabezados del
  documento enlazado.

## 5. Verificación

- [x] 5.1 Correr la skill `verificar`: `gradlew build` y la colección Bruno en verde, con los conteos
  reales. Nada de lo que cambia se ejecuta, pero el ciclo exige las dos capas.
