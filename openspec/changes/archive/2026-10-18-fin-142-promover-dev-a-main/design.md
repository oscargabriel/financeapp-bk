## Context

Neon tiene el `schema.sql` de `0ab5e6f` (hasta `20261017_02`) con la demo, y el servicio corre
`0351994`. Entre `0ab5e6f` y `d4f93fa`, lo único que cambia en `docs/database/` es
`20261018_01_conversaciones_del_asistente.sql` (y su copia en `schema.sql`): una tabla nueva,
`finance.assistant_conversations`, que el encabezado manda aplicar **antes** del despliegue porque
la app nueva la consulta en cada mensaje al asistente. `demo-data.sql` no cambió.

En FIN-134 la recreación iba en dos tiempos (esquema antes del merge, demo después) porque el
esquema y la demo nuevos rompían a la app vieja: orígenes `EMAIL` y `WEB_CHAT` que no conocía, y el
CHECK de grupo en pendientes.

## Goals / Non-Goals

**Goals:**

- Que la app nueva arranque contra el esquema que necesita.
- Que no haya una ventana con la base vacía ni con la app vieja leyendo datos que no entiende.

**Non-Goals:**

- Conservar los datos creados en producción desde el 17-10-2026 (decisión del usuario).

## Decisions

### Todo antes del merge, demo incluida

Snapshot, `DROP SCHEMA`, `schema.sql`, `seed.sql`, la tasa, `demo-data.sql`, las comprobaciones y la
comparación, en ese orden, y después el merge.

La app vieja (`0351994`) funciona sobre la base recreada: la tabla nueva no la lee, y la demo es la
misma que ya está cargada hoy en Neon. No hay ninguna ventana en que `demo@` no exista.

Descartadas:

- **En dos tiempos, como en FIN-134.** Dejaría a la app vieja sin usuarios entre la recreación y el
  despliegue, y no evita ningún fallo: lo que la obligaba en FIN-134 no está en este tramo.
- **Todo después del despliegue.** La revisión nueva arrancaría sin `assistant_conversations`:
  `DatabaseStartupCheck` solo hace `SELECT 1` y la dejaría levantar, y el asistente fallaría en cada
  mensaje hasta la recreación.

### Recrear en vez de aplicar `20261018_01`

Lo decidió el usuario el 18-10-2026, siguiendo la decisión del epic FIN-13. Aplicar el update
conservaría los datos, pero dejaría el registro con una recreación y un update encima, y el epic
pide recrear mientras la app siga en pruebas. Se anota en `proposal.md` lo que se pierde.

## Risks / Trade-offs

- **Sin snapshot no hay vuelta atrás de la base** → el snapshot va primero en el script; si el
  usuario lo omite, como en FIN-43 y FIN-134, se anota en el registro.
- **El editor SQL de Neon no corre `demo-data.sql` ni `check-saldos.sql`** → se prepara la demo en
  SQL plano y la consulta de saldos sin el `DO`, como describe *Crear la base desde cero*, y se
  ensayan las dos versiones.
- **Revertir el merge no revierte la base** → la app vieja funciona sobre el esquema nuevo (ver
  arriba), así que revertir el commit en `main` basta.
