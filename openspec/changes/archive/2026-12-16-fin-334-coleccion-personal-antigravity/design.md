# Design

## Context

Ver `proposal.md` para la motivación. El diagnóstico verificado en el entorno actual muestra tres hechos:

1. `.claude/scripts/guardia.ps1` ya permite `read_file`, `write_file` y `edit_file` sobre requests de `bruno-personal/`: su expresión `$secretos` solo bloquea `bruno-personal[\\/]+environments`, mientras que `run_command` bloquea cualquier mención a `bruno-personal`.
2. En Antigravity CLI, `read_file` sobre un archivo fuera de `environments/` (`bruno-personal/opencollection.yml`) falla con `Matches user-configured deny rule`, porque las reglas `deny` de usuario en `~/.gemini/antigravity-cli/settings.json` cubren toda la carpeta `bruno-personal/` en vez de solo `bruno-personal/environments`.
3. Antigravity CLI protege `~/.gemini/antigravity-cli/settings.json` con un límite duro de sistema (`Matches hardcoded system protection boundary rule`), de modo que ningún agente puede leerlo ni editarlo.

## Goals / Non-Goals

**Goals:**
- Alinear las reglas `deny` de usuario de Antigravity con `.claude/settings.json` y `guardia.ps1`: permitir herramientas de archivo sobre requests de `bruno-personal/` y mantener bloqueado `bruno-personal/environments`.
- Documentar en `.agents/rules/antigravity.md` la regla exacta de `deny` para `bruno-personal/environments` (ruta absoluta, sin comodines).
- Replicar en `bruno-personal/` los 9 requests nuevos de `FIN-317` y el request nuevo de `FIN-318` (10 archivos en total), sin bloque `runtime` (aserciones ni tests) y sin ejecutarlos.
- Verificar en Antigravity tanto el acceso permitido sobre requests como los dos bloqueos (`bruno-personal/environments` en herramientas de archivo y `bruno-personal` en shell).

**Non-Goals:**
- Cambiar `.claude/scripts/guardia.ps1` ni `.claude/settings.json`.
- Versionar archivos dentro de `bruno-personal/` ni ejecutar requests contra Neon.
- Replicar los ajustes de scripts/tests de los 5 requests preexistentes modificados en `FIN-317` (`installments/login.yml`, `pending-installments/login.yml`, `recurrences/login.yml`, `recurrences/alta-dia-31.yml`, `recurrences/ocurrencias-dia-31.yml`), ya que `bruno-personal/` no lleva tests.

## Decisions

### 1. Ajuste de `~/.gemini/antigravity-cli/settings.json` a cargo del usuario antes de aplicar

- **Decisión:** El usuario reemplaza en su `~/.gemini/antigravity-cli/settings.json` las reglas `deny` de herramientas de archivo que apuntan a `<ruta-absoluta-al-repo>/bruno-personal` por `<ruta-absoluta-al-repo>/bruno-personal/environments` antes de abrir la sesión de `aplica`.
- **Alternativa descartada:** Que el agente edite `settings.json` o ejecute un script para modificarlo. Descartada porque viola el límite duro de protección de Antigravity CLI (`hardcoded system protection boundary rule`).

### 2. Conservar `deny` de usuario sobre `bruno-personal/environments` con ruta absoluta sin comodines

- **Decisión:** Mantener reglas `deny` explícitas en la configuración de usuario apuntando a `<ruta-absoluta-al-repo>/bruno-personal/environments` (sin globs, según el requisito de Antigravity documentado en `.agents/rules/antigravity.md`).
- **Alternativa descartada:** Quitar por completo las reglas `deny` sobre `bruno-personal` y confiar únicamente en `guardia.ps1`. Descartada para preservar defensa en profundidad tanto en `accept-edits` como en el sandbox de modo `auto`.

### 3. Replicar los 9 requests de `FIN-317` más el caso adicional de `FIN-318`

- **Decisión:** Replicar en este mismo change los 10 requests nuevos (`bruno/monthly-spending/` x2, `bruno/reports/` x5, `bruno/shares/` x2 de `FIN-317`, y `bruno/auth/login-payload-invalido.yml` de `FIN-318`), conservando `info`, `http` (método, URL, cuerpo, `auth`), `settings` y `docs` si aplica, y omitiendo `runtime` (aserciones y tests) para seguir la convención de `bruno-personal/` definida en `AGENTS.md`.
- **Alternativa descartada:** Dejar el request de `FIN-318` fuera de este change. Descartada porque fue registrado en `FIN-334` como caso adicional del mismo bloqueo.

## Risks / Trade-offs

- **Sesión arrancada antes del ajuste de `settings.json`** → Al trabajar en sesión nueva (`aplica fin-334-coleccion-personal-antigravity`) después de que el usuario edite `~/.gemini/antigravity-cli/settings.json`, Antigravity carga las reglas actualizadas; además, el grupo de réplica verifica lectura/escritura antes de copiar los 10 archivos y se detiene si el bloqueo persiste.
- **Archivos fuera de git no visibles en el PR** → `bruno-personal/` está en `.gitignore`; se mitiga verificando en la sesión cada archivo creado y dejando la comprobación visual en Bruno en la validación del usuario antes del pase.
