# Proposal

FIN-147, del epic FIN-11 (Asistente y Telegram). Salió de una prueba del usuario el 18-10-2026: dos
cuentas con el mismo celular, y el bot seguía respondiendo a la principal.

## Why

`finance.users.phone` no tiene índice único, a diferencia del correo, la cuenta Google y el chat de
Telegram. El alta y el perfil guardan cualquier `phone` aunque ya sea de otro usuario, y el bot tuvo
que tratar el teléfono repetido como un caso aparte: no vincula a ninguno de los dos. El celular es
la llave de la vinculación con Telegram, así que tiene que identificar a una sola persona.

Aplica la decisión del epic del 18-10-2026: «El `phone` es único entre los usuarios no borrados,
como el correo: el alta y el perfil responden 409 si ya es de otro usuario. Los duplicados de hoy no
se limpian, porque la base de Neon se recrea en el próximo despliegue».

## What Changes

- Índice único parcial `ux_users_phone` sobre `finance.users (phone)`, solo para los no nulos y no
  borrados, en `schema.sql`, en un update nuevo de `docs/database/update/` y en `modelo-datos.md`.
- `POST /api/auth/register` con el `phone` de otro usuario no borrado responde 409
  `DUPLICATE_RESOURCE` en `phone` y no crea el usuario. Va después del 409 de correo repetido.
- `PATCH /api/users/me` con el `phone` de otro usuario responde 409 `DUPLICATE_RESOURCE` en `phone`
  y no aplica nada del parche. Mandar el propio `phone` sigue dando 200. Es el último paso del orden
  de validaciones, después de la tasa de la moneda nueva.
- El 409 sale del índice, no de una consulta previa: dos altas o parches simultáneos con el mismo
  celular reciben el mismo 409, no un 500.
- El `phone` de un usuario borrado lógicamente queda libre.
- El bot ya no contempla un teléfono de dos usuarios: la vinculación busca un solo usuario. Se
  retiran el escenario de la spec `telegram`, los usuarios `telegram-par*` de `test-data.sql` y sus
  tres requests de `bruno/telegram/`.
- `demo-data.sql` le da a `dev@` un celular distinto del de `demo@`, que hoy comparten.
- La colección de `bruno/users/` deja de usar celulares de otros usuarios (el de `prueba@` en el
  alta y el de la demo en el parche) y gana los requests del 409.
- Contrato: `docs/api/auth.md`, `docs/api/usuarios.md` y la fila de 409 de `generalidades.md`.
  Las filas de `contrato-api.md` no listan errores y su «Para qué» no cambia: no se tocan.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `usuarios`: el celular es único entre los usuarios no borrados; el orden de validaciones del alta
  y del parche suma el 409 en `phone`.
- `telegram`: una vinculación fallida ya no incluye el caso de un teléfono de dos usuarios.

## Impact

- Base: `docs/database/schema.sql`, `docs/database/update/20261020_02_celular_unico.sql`,
  `docs/database/modelo-datos.md`, `docs/database/test-data.sql`, `docs/database/demo-data.sql`.
  El update modifica una tabla: reinicia los datos de la base local. En Neon no se aplica: la
  promoción recrea el esquema con `schema.sql`.
- Código: `UserR2dbcAdapter` (traduce la violación del índice al campo que corresponde) y
  `TelegramChatR2dbcAdapter` (busca un solo usuario por teléfono). Los casos de uso no cambian.
- `bruno/auth/`, `bruno/users/` y `bruno/telegram/`.
- Contrato: el alta y el perfil tienen un 409 nuevo en `phone`, que el front puede mostrar en el
  campo de celular. Se resuelve al entregar con *El contrato* de `tareas-jira`.

## Fuera de alcance

- Limpiar los duplicados de Neon: la base se recrea en el próximo despliegue (decisión del epic,
  18-10-2026).
- Desvincular Telegram desde el perfil o con `/desvincular`: son FIN-148 y FIN-149.
- Mostrar el 409 de celular en el registro y el perfil del front.
