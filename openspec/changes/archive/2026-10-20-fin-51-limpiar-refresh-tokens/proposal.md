# Proposal

Origen: FIN-51, del epic FIN-6 (Identidad y sesiones). Surgió en FIN-47, que dejó anotado en su
`design.md` (*Risks / Trade-offs*) que las filas de `refresh_tokens` crecen sin límite.

## Why

`finance.refresh_tokens` guarda una fila por login y otra por cada refresco, y ninguna se borra. Con
el access de 1 hora, una sesión que se usa todo el día deja unas 24 filas, y todas siguen en la tabla
cuando la sesión ya no sirve. Hoy no estorba, pero la tabla crece sin techo y la consulta de la
rotación trabaja sobre ella.

## What Changes

- Cada vez que se abre una sesión (login con contraseña, registro con Google, login con Google) se
  borran de `finance.refresh_tokens` las filas de **cualquier usuario** cuya sesión venció hace más
  de 7 días.
- Las filas de una sesión vigente no se tocan, aunque estén usadas o revocadas: la detección de reuso
  las necesita. Tampoco las de una sesión vencida hace menos de 7 días, que quedan como rastro para
  explicar por qué se cerró una sesión.
- La verificación con Bruno gana una comprobación en SQL, `docs/database/check-refresh-tokens.sql`,
  que `verificar-bruno.ps1` corre después de la colección: la limpieza no se ve desde el API, porque
  un refresh vencido da 401 exista o no su fila.

El mecanismo (al abrir sesión y no una tarea programada) y el margen de 7 días se explican en
`design.md`.

Decisiones del epic FIN-6 que aplica: «Access de 1 hora y refresh de 24 horas con tope fijo desde el
login» (12-10-2026). El tope fijo es lo que hace que todas las filas de una sesión venzan a la vez y
que la limpieza pueda decidir por `expires_at` sin mirar la familia.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `auth`: requisito nuevo sobre cuánto tiempo se conservan las filas de una sesión vencida y cuándo
  se borran.

## Impact

- `core`: `SesionRepositoryPort` (operación nueva), `SesionR2dbcAdapter` (el `DELETE`),
  `AperturaDeSesion` (la llama antes de abrir la sesión) y sus tests.
- Base de datos: ningún cambio de esquema ni `update/`. `test-data.sql` agrega filas de prueba.
- Verificación: `check-refresh-tokens.sql`, un paso en `verificar-bruno.ps1` con el código de salida
  6, y su mención en `AGENTS.md` y en la skill `verificar`.
- `docs/database/modelo-datos.md`: deja de decir que las filas vencidas no se borran.
- API: sin cambios. El login hace una sentencia más.

## Fuera de alcance

- Un índice sobre `expires_at`: con la limpieza la tabla queda en cientos de filas. Si el número de
  usuarios crece, se agrega en un issue aparte.
- Borrar las filas al refrescar o al cerrar sesión, y cualquier endpoint o tarea programada para
  limpiar.
- Cambiar el comentario de la tabla en `schema.sql`, que obligaría a un `update/` en Neon sin cambiar
  nada de lo que hace la base.
