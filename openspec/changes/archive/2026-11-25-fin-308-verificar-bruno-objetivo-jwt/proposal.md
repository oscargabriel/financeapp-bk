# Proposal

Origen: **FIN-308** (epic **FIN-74**). Reportado por el `aplicador` al implementar FIN-289.

Decisiones de `## Decisiones` de FIN-74 que aplica:
- *Los bugs y descubrimientos que salen al implementar van al epic de la tarea donde aparecieron (13-10-2026)*: FIN-308 se registró en FIN-74 desde FIN-289.
- *`AGENTS.md` guarda reglas, no historia: un change no le agrega claves ni el porqué, que va en su `design.md` (14-10-2026)*: el porqué del diseño queda en `design.md` y el uso en `docs/verificacion.md`, sin agregar historia a `AGENTS.md`.

## Why

Al ejecutar `.claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo <carpeta>` sobre cualquier carpeta de `bruno/` que autentica con Bearer (como `monthly-spending`), los requests fallan con `401` porque `accessToken` solo se produce al correr `bruno/auth/login.yml`. Eso obliga a correr la colección entera en cada iteración o produce un falso rojo al verificar una carpeta puntual.

## What Changes

- `.claude/scripts/verificar-bruno.ps1`: al recibir `-Objetivo` distinto de la colección entera (`.`) y fuera de `auth/`, anteponer `auth/login.yml` en la misma invocación de `bru run` para poblar `accessToken` antes de ejecutar el objetivo.
- `docs/verificacion.md`: documentar cómo funciona `-Objetivo <carpeta>` con el JWT y el equivalente al invocar `bru run` suelto.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna (`skip_specs: true` en `.openspec.yaml`: es una `Tarea` de `deuda-tecnica` sobre el script local de verificación y su documentación, sin cambios de comportamiento observable del backend ni del contrato del API).

## Impact

- `.claude/scripts/verificar-bruno.ps1`
- `docs/verificacion.md`
- Sin cambios en `src/`, `bruno/`, `bruno-personal/`, esquema de base de datos ni despliegue.

## Fuera de alcance

- Correr `docs/database/check-refresh-tokens.sql` en corridas parciales con `-Objetivo`. Descartado al proponer: ese chequeo valida el estado de `refresh_tokens` tras la colección entera; una corrida parcial no ejecuta todo el flujo de `auth/`.
- Modificar los requests o aserciones de `bruno/` para autenticarse por su cuenta. Descartado al proponer: el primer criterio de FIN-308 pide no cambiar las aserciones de las carpetas y mantener `auth/login.yml` como única fuente de `accessToken`.
