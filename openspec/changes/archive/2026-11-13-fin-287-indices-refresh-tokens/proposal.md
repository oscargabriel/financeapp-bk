# Proposal

Origen: FIN-287, del epic FIN-6 (autenticación y sesiones). Es el punto 7 de rendimiento de la
revisión de seguridad y rendimiento del back, en su parte de índices; el encargo del usuario, del
10-11-2026, fue:

> ejecuta todos excepto el punto 1 de rendimiento y 3 y 4 de seguridad

## Why

`finance.refresh_tokens` crece con cada login y cada refresco, y solo tiene el único de `token_hash`
y el índice de `family_id`. Dos operaciones la recorren entera:

- `SesionR2dbcAdapter.BORRAR_VENCIDAS` (`DELETE … WHERE expires_at < :antesDe`) corre en cada
  apertura de sesión (`AperturaDeSesion`), para todos los usuarios.
- `user_id` es una clave foránea con `ON DELETE CASCADE` hacia `finance.users` sin índice: borrar un
  usuario busca sus filas sin índice.

## What Changes

- `finance.refresh_tokens` gana `ix_refresh_tokens_expires` sobre `(expires_at)` y
  `ix_refresh_tokens_user` sobre `(user_id)`, en `schema.sql` y en un update nuevo de
  `docs/database/update/`, tal como los fija el `## Modelo de datos` de la tarea.
- El update no modifica filas ni columnas: no reinicia los datos locales, y en Neon puede aplicarse
  antes o después del despliegue (la app no cambia).
- `modelo-datos.md`, en *Sesiones y refresh tokens*, nombra los dos índices y qué sirve cada uno. Hoy
  no lista índices de la tabla; el criterio de la tarea lo pide solo si los lista, y se agrega una
  frase porque el borrado de vencidas ya está descrito ahí.

Ningún código Java cambia, ni respuesta del API. Es una `Tarea` `deuda-tecnica` sin comportamiento
observable: lleva `skip_specs: true` y `design.md`.

El criterio de la tarea habla de «la comparación de esquemas de `docs/despliegue.md`». La que prueba
que `schema.sql` y `update/` no divergen es *Comprobar que `schema.sql` y `update/` no han divergido*
de `docs/database/modelo-datos.md`; la de `despliegue.md` compara Neon con lo esperado y se corre al
promover, no en este change. Se corre la de `modelo-datos.md`.

Decisiones del epic FIN-6: ninguna toca índices; el change no cambia la vida de las sesiones
(access de 1 hora, refresh de 24 horas con tope fijo, del 12-10-2026) ni el borrado de vencidas.

## Fuera de alcance

- Los totales históricos del saldo, la otra parte del punto 7: la tarea los deja fuera porque a la
  escala de hoy no hay un cambio concreto que hacer.
- Cambiar `BORRAR_VENCIDAS`, su frecuencia o el margen de 7 días (FIN-51).
- Índices de otras tablas.
- Aplicar el update en Neon: va con la promoción, según `docs/despliegue.md`.
