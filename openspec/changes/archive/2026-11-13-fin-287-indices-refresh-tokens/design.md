# Design

## Contexto

Las columnas y los nombres de los índices los fija el `## Modelo de datos` de FIN-287; aquí solo se
decide cómo se crean.

## Decisiones

### `CREATE INDEX` normal dentro de la transacción del update

Los dos índices se crean con `CREATE INDEX` dentro del `BEGIN; … COMMIT;` que llevan todos los
updates.

- Se descartó `CREATE INDEX CONCURRENTLY`: no corre dentro de una transacción, y si falla deja un
  índice `INVALID` que hay que borrar a mano. Lo que compra —no bloquear escrituras mientras se
  construye— no hace falta aquí: la tabla solo guarda las sesiones vigentes y las vencidas de los
  últimos 7 días, así que el bloqueo de un `CREATE INDEX` dura milisegundos. Un login o un refresco
  que llegue en ese instante espera, no falla.
- Se descartó `IF NOT EXISTS`: ningún update lo usa, y un índice que ya existe significa que el
  update se aplicó dos veces; con `ON_ERROR_STOP=1` eso tiene que parar.

### Índices simples, no parciales ni compuestos

- `expires_at` sola: `BORRAR_VENCIDAS` filtra solo por `expires_at < :antesDe`, para todos los
  usuarios. Un índice parcial (por ejemplo, solo las filas usadas o revocadas) no sirve a esa
  consulta, que también borra filas nunca usadas.
- `user_id` sola: es la búsqueda que hace el `ON DELETE CASCADE` al borrar un usuario. Un compuesto
  `(user_id, expires_at)` no lo pide ninguna consulta de hoy.

Con pocas filas el planificador puede seguir eligiendo el recorrido secuencial, y está bien: el
índice importa cuando la tabla crece. Por eso la verificación prueba que el índice **se puede
usar** (`EXPLAIN` con `enable_seqscan = off`), no que se use con los datos locales.

## Casos borde de transiciones

No aplica: el change no agrega ni cambia ninguna transición de estado.

## Riesgos

- Ninguno sobre los datos: el update no toca filas. Rollback: `DROP INDEX` de los dos, en el
  encabezado del update.
