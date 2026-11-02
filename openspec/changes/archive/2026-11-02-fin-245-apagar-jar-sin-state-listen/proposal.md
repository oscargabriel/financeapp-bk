# Proposal

Origen: FIN-245, epic FIN-74 (Calidad y mantenimiento). Surgió en FIN-237.

## Why

El paso 3 de *El primer mensaje contra Gemini* en `docs/verificaciones-manuales.md` apaga el jar con
`Get-NetTCPConnection -LocalPort 8081 -State Listen`. En Windows build 10.0.26300 ese filtro no
encuentra el socket, así que el bloque no cierra nada y el jar queda arriba ocupando el puerto de los
agentes.

## What Changes

- El bloque del paso 3 encuentra el proceso con el mismo criterio que `QuienEscucha` de
  `.claude/scripts/servidores.ps1`: sin `-State Listen`, con extremo remoto vacío, dueño real y estado
  distinto de `Bound`.
- Se conservan las dos decisiones de FIN-204: la app se levanta con el jar y el bloque lo corre el
  usuario, porque un agente no cierra procesos.

Se aplica la decisión del epic del 28-10-2026: cada quien que levanta la app tiene su puerto (8081
para los agentes del back) y los agentes no cierran procesos ajenos.

El segundo criterio de la tarea pide tests de la capa que toca: el cambio es solo de documentación,
así que no hay capa con tests. La prueba del bloque es correr su filtro contra una app real (tarea
1.2), además de `gradlew build` y `bru run`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: `skip_specs: true`, el cambio no altera el comportamiento del sistema.

## Fuera de alcance

- `servidores.ps1` y `verificar-bruno.ps1`: ya usan el criterio correcto.
- Cambiar el bloque por `servidores.ps1 -Detener`: FIN-204 deja el jar y el apagado a cargo del usuario,
  y ese script solo cierra lo que él mismo levantó.
- Los demás registros de `docs/verificaciones-manuales.md`: es el único bloque del documento con
  `-State Listen` o `Stop-Process`.

## Impact

Solo `docs/verificaciones-manuales.md`. Sin cambios en código, API ni base.
