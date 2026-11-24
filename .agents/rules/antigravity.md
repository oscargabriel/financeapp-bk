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
| Subagente (`aplicador`, `probador`, `verificador`) | `invoke_subagent` con el agente `<x>` y el prompt completo que lleva en Claude: el change, el rango, la línea «Skills:» y las reglas de `.agents/rules/` que tocan los archivos del tramo. Nace sin el historial de la sesión |
| `verificar` | La sesión lanza `verificador` con el pedido de seguir `.claude/skills/verificar/SKILL.md` y devolver su reporte |
| Comandos de OpenSpec | Skill `openspec-<x>` o workflow `opsx-<x>` |
| Leer y editar | `read_file`, que también lista carpetas; las búsquedas, con `rg` por `run_command`. Se edita con `edit_file` y `write_file`, que valen donde una skill dice `Edit` o `Write` |
| Segundo plano | Un servidor va con `run_command` e `IsDaemon: true`, se espera con `schedule` y se cierra con `manage_task` (`Action: kill`) |
| Scratchpad | `$env:TEMP/fin-<n>/`, fuera del repo |
| Modelos | La sesión corre con Gemini 4 Neon (Medium), que toma de la configuración de usuario de agy; el hook `SessionStart` (`modelo.ps1`) avisa si arranca con otro. Los tres subagentes llevan `model: flash`, que con la suscripción corre como Gemini 4 Hydrogen High. En el frontmatter, `pro` es Hydrogen XHigh e `inherit` el modelo de la sesión; ningún valor da Gemini 3.8 Flash |

**Esperas.** `invoke_subagent` es asíncrono: el subagente contesta con `send_message`, y la sesión
espera ese mensaje sin consultar mientras tanto. Un comando de más de un minuto (`gradlew build`,
`verificar-bruno.ps1`, `entregar.ps1`) pasa solo a segundo plano al vencer su `WaitMsBeforeAsync`, y
la sesión recibe un aviso cuando termina: no se sigue con esperas cortas, porque cada consulta relee
todo el contexto.

## Permisos

- Se trabaja sin `--sandbox`: dentro no hay red, no está `java` y no se puede escribir en el repo.
  Nunca `--dangerously-skip-permissions`.
- El modo es `accept-edits`. La configuración de usuario deja correr sin preguntar `git`, `bru`,
  `openspec`, `node`, `npx`, `ng`, `npm`, `gradlew` y los scripts del proyecto; lo demás pide
  aprobación. Un script se llama siempre `pwsh -NoProfile -File .claude/scripts/<x>.ps1 …` (o
  `../.claude/scripts/` para `jira.ps1` y `entregar.ps1`), con `/` y la ruta relativa: así coincide
  con el permiso.
- `guardia.ps1` es el hook `PreToolUse` de `run_command`, `read_file`, `write_file` y `edit_file`:
  niega lo mismo que en Claude y además leer un archivo de secretos.
- El MCP `atlassian` se autentica una vez por máquina desde la TUI de `agy`, al primer uso. Sin eso,
  el ciclo sigue con `jira.ps1` (*Sin `jira.ps1`* de `jira-falla.md` es el caso inverso).

## Mientras se compara con Claude

- **Una tarea de Antigravity a la vez**, completa con el mismo agente.
- **Si un subagente falla o no responde**, la sesión para y le dice al usuario qué pasó. No hace su
  trabajo: con Codex lo hizo, con todo su contexto encima.
