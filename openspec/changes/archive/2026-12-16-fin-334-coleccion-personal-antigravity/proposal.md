# Proposal

Origen: `FIN-334` (epic `FIN-74`). Encargo del 16-12-2026 durante `FIN-317` («sigamos sin eso, crea una tarea en jira con esto y luego lo solucionamos»), ampliado el 16-12-2026 con el comentario del caso adicional salido de `FIN-318`.

Decisiones de `FIN-74` que aplica:
- `AGENTS.md` guarda reglas, no historia: la regla operativa va en `.agents/rules/antigravity.md` y el porqué en `design.md` (14-10-2026).
- La configuración compartida de agentes (`.claude/`, `AGENTS.md`, `openspec/config.yaml`, `.mcp.json`) se mantiene desde la raíz `1-finanzas`, por lo que este change no la modifica (14-10-2026).

## Why

Al trabajar en Antigravity CLI, las reglas `deny` de configuración de usuario bloquean `read_file` y `write_file` sobre toda la carpeta `bruno-personal/` en lugar de restringirse a `bruno-personal/environments/`. Esto impide cumplir la regla de `AGENTS.md` de replicar en `bruno-personal/` cada request nuevo o modificado de `bruno/` (lo que ya dejó 9 requests pendientes en `FIN-317` y 1 en `FIN-318`), a pesar de que `guardia.ps1` ya protege `bruno-personal/environments/` y bloquea todo acceso por shell.

## What Changes

- Documentar en `.agents/rules/antigravity.md` que las reglas `deny` de usuario de Antigravity deben apuntar a `<repo>/bruno-personal/environments` (ruta absoluta, sin comodines) y no a la carpeta completa `bruno-personal/`, manteniendo bloqueados los entornos y cualquier comando de shell en `guardia.ps1`.
- Ajustar manualmente por parte del usuario las reglas `deny` en `~/.gemini/antigravity-cli/settings.json` (inaccesible al agente por límite fijo de protección del CLI) para desbloquear `read_file`, `write_file` y `edit_file` sobre los requests de `bruno-personal/` manteniendo bloqueado `bruno-personal/environments/`.
- Replicar en `bruno-personal/` (sin ejecutar, solo ruta, cuerpo y autenticación, sin aserciones ni tests) los 9 requests nuevos de `FIN-317` (`monthly-spending/`, `reports/` y `shares/`) y el request nuevo de `FIN-318` (`auth/login-payload-invalido.yml`).
- Verificar en Antigravity que la lectura y escritura sobre requests de `bruno-personal/` funcionan, mientras `bruno-personal/environments/` y cualquier comando de shell sobre `bruno-personal` siguen bloqueados.

## Capabilities

### New Capabilities

_(ninguna: cambio de configuración de agente y colección personal fuera de git, sin cambio de comportamiento del backend; `.openspec.yaml` declara `skip_specs: true`.)_

### Modified Capabilities

_(ninguna.)_

## Fuera de alcance

- Modificar `.claude/scripts/guardia.ps1` o `.claude/settings.json`. Descartado al proponer: ambos ya permiten leer y editar requests de `bruno-personal/` y bloquean únicamente `bruno-personal/environments/` y comandos de shell.
- Ejecutar los requests replicados de `bruno-personal/` contra Neon. Descartado al proponer: `bruno-personal/` apunta a producción y la tarea exige replicarlos sin ejecutar.

## Impact

- `.agents/rules/antigravity.md` (único archivo versionado tocado fuera de `openspec/`).
- Configuración de usuario local de Antigravity (`~/.gemini/antigravity-cli/settings.json`), fuera del repo y aplicada por el usuario.
- `bruno-personal/` (ignorado por git): 10 archivos `.yml` nuevos en `monthly-spending/`, `reports/`, `shares/` y `auth/`.
- Sin impacto en código Java, base de datos, contratos de API ni specs de comportamiento.
