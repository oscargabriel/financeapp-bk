# Proposal

Origen: FIN-204, del epic FIN-74 (Calidad y mantenimiento).

## Why

La tabla de Puertos de `AGENTS.md` dejó el 8082 para el back del `probador` de financeapp-fr y el
8081 para los agentes de este repo, que levantan y apagan con `.claude/scripts/servidores.ps1`.
`docs/verificaciones-manuales.md` todavía levanta la app en el 8082 con `bootRun`, la del arranque en
el 8080 del usuario, y *El primer mensaje contra Gemini* la apaga con `netstat` y `taskkill`, que los
agentes no tienen permitido. Un `probador` que siga el documento choca con el del front o se queda
sin poder apagar.

Aplica la decisión del epic del 28-10-2026: cada quien que levanta la app tiene su puerto (8080 y
4200 el usuario, 8081 los agentes del back, 8082 y 4201 el `probador` del front), los agentes
levantan y apagan con `servidores.ps1` y no cierran procesos ajenos.

## What Changes

- *La corrida* de *El asistente con audio e imagen contra Gemini* levanta la app con
  `servidores.ps1 -Levantar ASISTENTE_PROVEEDOR=gemini` y la apaga con `-Detener`; su URL y la de los
  registros que la reutilizan (*Varios archivos*, *Recibos por producto*, *La respuesta a una
  aclaración*, *La categoría de respaldo*, *La cuenta que nombra el usuario*) pasan al 8081, y «el
  log de la app» es `build/servidores/back.log`.
- *Arranque con `startup.db-check` activo* levanta con `servidores.ps1` en sus dos caminos: el 1 con
  `-Levantar` y `-Detener`, el 2 con `-Levantar SPRING_R2DBC_URL=…`, que sale con código 3 sin dejar
  nada anotado. Las líneas esperadas dicen `port 8081`.
- *El primer mensaje contra Gemini* conserva el jar, ahora con `SERVER_PORT=8081`, y su apagado es
  un bloque aparte para que lo corra el usuario, sin `netstat` ni `taskkill`.
- *El bot de Telegram* levanta con `servidores.ps1`, con los secretos del bot como variables de la
  terminal y no como argumentos, apunta el túnel al 8081 y apaga con `-Detener` en *Al terminar*.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: el change solo toca documentación de verificación (`skip_specs: true`).

## Impact

- `docs/verificaciones-manuales.md`, único archivo que cambia.
- Ningún cambio de código, de configuración ni de `bruno/`.

## Fuera de alcance

- `AGENTS.md` no se toca: la nota sobre los registros viejos del 8082 la quita la configuración de
  agentes desde la raíz (criterio de FIN-204 y decisión del 14-10-2026 del epic).
- `servidores.ps1`, `probador.md` y `verificar`: ya usan el 8081 y son configuración de agentes.
- Volver a correr los registros contra Gemini o contra un bot real: el change cambia cómo se
  levanta la app, no lo que se verifica, y sus resultados fechados quedan como están.
