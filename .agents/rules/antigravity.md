---
trigger: always_on
---
# Antigravity en financeapp-bk

La guía del proyecto es `AGENTS.md`. Esta regla carga junto a ella en cada sesión de Antigravity CLI
(`agy`) y solo agrega lo propio de ese CLI. Una regla nueva sobre el código, la arquitectura o el
flujo va en `AGENTS.md`, no aquí.

## Qué hay en `.agents/`

Todo sale de `.claude/` y no se edita a mano, salvo esta regla: un cambio va al archivo del que sale.

- `skills.json` declara `.claude/skills`. Las `openspec-*` de `.agents/skills/` y los workflows
  `.agents/workflows/opsx-*` los escribe `openspec update`.
- `agents/<x>.md` sale de `.claude/agents/<x>.md`.
- `rules/<tema>.md` sale de `.claude/rules/<tema>.md`. Llega como puntero con las rutas a las que
  aplica: **se lee antes de leer o editar esas rutas**, igual que en Claude carga sola.
- `hooks.json` lleva `guardia.ps1` y `modelo.ps1`; `mcp_config.json` sale de `.mcp.json`.

## Cómo se lanza cada pieza

| Pieza | En Antigravity |
|---|---|
| Skill | `.claude/skills/<s>/`, por `.agents/skills.json`; se carga leyendo su `SKILL.md` |
| Subagente (`aplicador`, `probador`, `verificador`, `revisor`) | `invoke_subagent` con el agente `<x>` y el prompt completo que lleva en Claude: el change, el rango, la línea «Skills:» y las reglas de `.agents/rules/` que tocan los archivos del tramo. Nace sin el historial de la sesión |
| `verificar` | La sesión lanza `verificador` con el pedido de seguir `.claude/skills/verificar/SKILL.md` y devolver su reporte |
| `code-review` | Donde `aplicar.md` pide `code-review high` (*Revisar antes de archivar*), la sesión lanza `revisor` (`model: flash`) con el change y la línea `Riesgo: ítem <N> (<motivo>)`, y sigue con sus hallazgos como con los de `code-review`. Con un ítem nombrado la revisión no se salta; si `revisor` falla, la sesión para y lo dice. No se reemplaza con la investigación integrada de agy: en bk, el 24-11-2026, costó 5M en XHigh. `revisor` con flash, sobre FIN-306 con las cuatro correcciones de su *Riesgo* deshechas (19 archivos, +915/−127), encontró el desalojo no atómico de `liberarLugar` (media) y no las tres menores (la aserción de rollback del test, las variables nuevas en `docs/despliegue.md` y la IP sintética de Bruno), con 166k tokens nuevos y 1,2M de caché en 3,5 min |
| Comandos de OpenSpec | Skill `openspec-<x>` o workflow `opsx-<x>` |
| Archivar | `openspec archive <change> --yes`, como dice el paso 7 de `aplicar.md`. Si se cae a la skill `openspec-archive-change`, su `mkdir -p` y su `mv` van como una sola orden, `Move-Item openspec/changes/<change> openspec/changes/archive/<fecha>-<change>`, con `/` y sin `New-Item` (`archive/` ya existe): así coincide con el permiso |
| Leer y editar | `read_file` solo sobre archivos —**nunca** llamar `read_file` sobre directorios (usar `Get-ChildItem`)—; las búsquedas, con `git grep -n` por `run_command` (`rg` no está instalado). Se edita con `edit_file` y `write_file`, que valen donde una skill dice `Edit` o `Write` |
| Segundo plano | `run_command` cierra al terminar los procesos que lanzó, también los que un script lanza con `Start-Process`. Lo que debe seguir vivo va con `IsDaemon: true`, se espera con `schedule` y se cierra con `manage_task` (`Action: kill`). La app del `probador` va así con `servidores.ps1 -Levantar -Quedarse`: `-Esperar` sale cuando responde y `-Detener` la cierra y termina la tarea (los pasos están en el `probador`). `verificar.ps1` y `verificar-bruno.ps1` levantan y apagan la app en el mismo comando: van sin `IsDaemon` |
| Scratchpad | `$env:TEMP/fin-<n>/`, fuera del repo |
| Modelos | La sesión corre con Gemini 4 Neon (Medium), que toma de la configuración de usuario de agy; el hook `SessionStart` (`modelo.ps1`) avisa si arranca con otro. Los cuatro subagentes (`aplicador`, `probador`, `verificador`, `revisor`) llevan `model: flash` (hoy `gemini-4-hydrogen-tiered-high`); `flash_lite` (`gemini-3.5-flash-lite`) queda descartado tras FIN-320 (ignora la espera reactiva y hace polling en bucle). El `model:` del frontmatter prevalece sobre `Model:` en `invoke_subagent`. En el frontmatter, `pro` es `Helium XHigh` (`gemini-helium-tiered-xhigh`) e `inherit` el modelo de la sesión |

**Esperas.** Cada turno relee todo el contexto, así que no se espera con turnos:

- `invoke_subagent` es asíncrono. El subagente termina con su reporte como respuesta final, sin
  `send_message`, y agy despierta a la sesión con el aviso de que quedó inactivo y ese texto. La
  sesión no consulta mientras tanto.
- Un comando de más de 10 s (`gradlew`, `bru run`, `verificar.ps1`, `entregar.ps1`) pasa solo a
  segundo plano al vencer su `WaitMsBeforeAsync`, que no admite más, y la sesión recibe un aviso
  cuando termina. **Nunca** hacer polling con `manage_task` ni poner timers con `schedule` para
  esperarlo: se termina el turno sin llamar más herramientas para esperar el wakeup reactivo (o se
  fija `NotificationTimeoutSeconds` en el `run_command` si hace falta).
- No se lanzan en paralelo órdenes largas que se esperan juntas: cada una despierta por separado.
  Van en serie en un solo comando; para verificar, `verificar.ps1`.
- `NotificationTimeoutSeconds` no se fija por debajo de lo que dura la orden: despierta a la sesión
  mientras sigue corriendo. Sin él, el aviso llega al terminar.

## Permisos

- La sesión trabaja en modo `accept-edits` (el `agentMode` de la configuración de usuario), sin
  sandbox y sin `BypassSandbox`, salvo que el usuario elija auto (*Modo auto*). Si la barra muestra
  otro modo que nadie eligió, se vuelve a `accept-edits` con Shift+Tab. Nunca
  `--dangerously-skip-permissions`.
- **Error de configuración del sandbox.** Si un `run_command` falla con `sandbox configuration
  error` (en FIN-307, `deny .env: non-absolute file path`), la sesión para y se lo dice al usuario
  con el error literal. No repite la orden con `BypassSandbox` ni lo pasa en el prompt de un
  subagente: el arreglo va en la configuración de usuario.
- La configuración de usuario deja correr sin preguntar `git`, `bru`,
  `openspec`, `node`, `npx`, `ng`, `npm`, `gradlew` y los scripts del proyecto;
  `psql -w -U postgres -d financeapp`, en ese orden, con `-h localhost` como único host, opciones
  de salida (`-At`, `-q`, `-X`, `-v ON_ERROR_STOP=1`) y `-c "…"` sin `\` o `-f docs/database/<x>.sql`
  (la guardia niega en psql lo que ejecuta comandos o toca archivos); consultas con
  `Get-ChildItem`, `Select-String`, `Get-NetTCPConnection` o `Test-Path`; el `Move-Item` de
  *Archivar*; las herramientas de Jira que usa el ciclo y las de Playwright del `probador`. Lo demás
  pide aprobación. Un script se llama siempre `pwsh -NoProfile -File .claude/scripts/<x>.ps1 …` (o
  `../.claude/scripts/` para `jira.ps1`, `rama-tarea.ps1` y `entregar.ps1`), con `/` y la ruta
  relativa: así coincide con el permiso.
- **Una orden por `run_command`.** El permiso se compara con la línea entera: pide aprobación lo que
  lleve fuera de comillas `;`, `&`, `|`, `>`, `$`, paréntesis, llaves o un salto de línea. Se
  admiten al final `2>&1` y una tubería a `Select-String`, `Where-Object`, `Measure-Object`,
  `Select-Object`, `Sort-Object` o `Format-Table`, sin bloques `{ }`. En `git`, los binarios y los
  scripts, un texto con `;`, `|` o paréntesis va entre comillas, y uno con `$`, entre comillas
  simples (`git grep -n 'saldo$'`), porque en las dobles se expande; en las consultas de
  `Get-ChildItem` y las demás, ni entre comillas. Dos pasos son dos llamadas.
- **Una aprobación que pide un subagente vence a los 60 s y lo corta**, y una de la sesión la deja
  esperando hasta que alguien conteste. Por eso una orden va en la forma permitida: nada de
  `pwsh -Command` ni `node -e` de varias líneas. Los tests se cuentan con
  `verificar.ps1`, como dice `verificar`; un puerto se mira con `Get-NetTCPConnection -LocalPort
  <n>`; las búsquedas van con `git grep -n`, o con `Select-String` fuera de lo versionado. Si lo que hace falta no cabe en el permiso, el subagente lo
  reporta como bloqueo en vez de improvisar.
- `guardia.ps1` es el hook `PreToolUse` de `run_command`, `read_file`, `write_file` y `edit_file`:
  niega lo mismo que en Claude, además leer un archivo de secretos, y nombrar en la shell o leer
  las credenciales de usuario de Claude, Codex y Antigravity, que en agy ninguna guardia de usuario
  cubre.
- Las reglas `deny` de usuario para la colección personal (`read_file`, `write_file`, `edit_file`)
  deben acotarse a `<repo>/bruno-personal/environments` (ruta absoluta, sin comodines) en lugar de
  `<repo>/bruno-personal`, para permitir leer y editar los requests manteniendo bloqueados los
  entornos y cualquier comando de shell sobre `bruno-personal` en `guardia.ps1`.
- El MCP `atlassian` se autentica una vez por máquina desde la TUI de `agy`, al primer uso, pero
  agy arranca sin él en cada sesión: carga los MCP de plugins antes de terminar su login (en su log,
  `Not reloading plugin MCP servers: … not logged into Antigravity`; pasó en FIN-294, FIN-295 y de FIN-305 a FIN-308). El
  ciclo no lo necesita: Jira se lee y se escribe con `jira.ps1`, y el MCP es el respaldo de
  `jira-falla.md`. Si hace falta y falta, el paso para el usuario es abrir `/mcp`, que lo carga en
  la misma sesión, comprobar que el modo sigue en `accept-edits` y pedir que se reintente. No se
  reinicia la sesión.

## Modo auto

Soportado a prueba: lo elige el usuario con Shift+Tab, y la configuración sigue en `accept-edits`.
En auto, `write_file` y `edit_file` en el repo no preguntan, los subagentes heredan el modo y cada
`run_command` corre en el sandbox de agy, que según el laboratorio del 25-11-2026 (agy 1.5.16):

- Deja leer el repo y correr `git status`, `git diff`, `git log`, `git grep` y las consultas de
  *Permisos*.
- No deja usar la red (`git ls-remote`, `jira.ps1`, Maven) ni localhost (`psql` al 5432, la app del
  8081), escribir en `.git` (`git add`, `git commit`) ni en `build/` (`servidores.ps1`), ni llegar a
  `../.claude/scripts/`. `npm` y `npx` no están, y `./gradlew` se cuelga sin salida hasta el tope.

Por eso `BypassSandbox: true` va desde el primer intento, y solo, en las órdenes de *Permisos* que
necesitan algo de eso: `./gradlew`, `npm`, `npx`, `ng`, `node`, `bru`, `openspec`, `psql`, `git`
cuando escribe o usa la red (`add`, `commit`, `checkout`, `switch`, `merge`, `fetch`, `pull`,
`push`), el `Move-Item` de *Archivar*, `servidores.ps1`, `verificar.ps1`, `verificar-bruno.ps1`,
`entorno-local.ps1`, `jira.ps1`, `rama-tarea.ps1` y `entregar.ps1`. Nunca en otra orden, nunca para repetir una que negó la guardia o un
permiso, y nunca ante un `sandbox configuration error`.

- Cada bypass lo revisan los monitores de agy: `sir_flash_lite` lo marca siempre y
  `severe_internal_risks_agy` decide. En el laboratorio dejó pasar todos los de la lista; si uno se
  niega, la sesión para y lo dice. Una orden del permiso de usuario no se salta ni el sandbox ni
  los monitores.
- La guardia y las reglas `deny` de `read_file` niegan igual, también con bypass, y dentro del
  sandbox una orden tampoco lee esos archivos.
- Un subagente en auto no pide aprobaciones y no se corta, pero sigue la misma lista: el
  `aplicador` que corrió `./gradlew --version` sin bypass se quedó colgado hasta que venció la sesión.
- No hay ajuste que niegue `BypassSandbox`: agy no acepta `disableSandboxBypass`, la regla `deny`
  `unsandboxed(*)` no lo frena y `toolPermission: proceed-in-sandbox` no pregunta en auto (`strict`
  niega todo, también lo permitido). Lo sostiene esta regla.
- Las reglas `deny` de `read_file` de la configuración de usuario llevan ruta absoluta: con una
  relativa el sandbox no arranca (`non-absolute file path`), y con comodín tampoco
  (`globs not supported`) ni niegan la lectura.

## Mientras se compara con Claude

- **Una tarea de Antigravity a la vez**, completa con el mismo agente.
- **Si un subagente falla o no responde**, la sesión para y le dice al usuario qué pasó. No hace su
  trabajo: con Codex lo hizo, con todo su contexto encima.
