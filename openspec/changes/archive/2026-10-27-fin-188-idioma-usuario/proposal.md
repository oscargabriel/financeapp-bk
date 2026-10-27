## Origen

FIN-188, del epic FIN-187 (Idioma: español e inglés).

## Why

La app va a usarse en español o en inglés, y cada usuario elige el suyo. Hoy `finance.users` no
guarda idioma y `finance.default_categories` tiene una sola semilla, en español: un usuario que entra
en inglés recibe categorías en español y el back no tiene dónde leer su preferencia. Esta tarea es la
base del epic: los errores (FIN-189) y los catálogos (FIN-191) traducidos, y el selector del front
(FIN-190), leen el idioma que aquí se guarda.

## What Changes

- `finance.users` gana `language` (`es` o `en`, por defecto `es`): los usuarios existentes quedan en
  español.
- `finance.default_categories` gana `language`, su único pasa de `(name)` a `(language, name)` y cada
  categoría por defecto gana su fila en inglés, con el mismo icono, color, orden, tipo y marca de
  respaldo.
- `GET /api/users/me`, y las respuestas de `PATCH /api/users/me` y `DELETE /api/users/me/telegram`,
  traen `language`, nunca `null`.
- `PATCH /api/users/me` acepta `language` (`es`/`en`, sin distinguir mayúsculas, guardado en
  minúsculas), y cuenta como campo modificable. Otro valor es 400 `VALIDATION_ERROR` en `language`.
- Cambiar el idioma renombra las dos categorías de respaldo vivas al nombre de la semilla del idioma
  nuevo, salvo la que choque con otra categoría viva del usuario, que conserva el suyo. Mandar el
  mismo idioma no renombra nada.
- `POST /api/auth/register` y `POST /api/auth/google/register` toman el idioma inicial de
  `Accept-Language` (`en` si entre `es` y `en` el preferido es `en`; si no, `es`) y copian la semilla
  de ese idioma.
- Los datos de prueba y de demo copian solo la semilla en español.

Decisiones del epic que aplica (todas del 26-10-2026):

- El idioma se guarda en el usuario (`es`/`en`); sin sesión el API usa `Accept-Language`, con `es` por
  defecto.
- Las categorías son datos del usuario: el registro las crea en su idioma y cambiar de idioma no las
  traduce, salvo las dos de respaldo, que el back renombra.
- Si al renombrar una de respaldo el usuario ya tiene otra categoría viva con ese nombre, la de
  respaldo conserva el suyo y el idioma cambia igual.

El change aplica sin cambios el `## Modelo de datos` y el `## Contrato` de la tarea.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `usuarios`: el perfil trae y modifica `language`, el cambio de idioma renombra las de respaldo y el
  alta, con contraseña o con Google, toma el idioma de `Accept-Language`.
- `categorias`: los nombres de las categorías de respaldo dependen del idioma, y el registro copia la
  semilla del idioma del usuario.

## Fuera de alcance

- La `description` de los errores en el idioma del usuario: FIN-189.
- Los catálogos traducidos: FIN-191.
- El asistente y el bot de Telegram siguen en español (fuera de alcance del epic).
- La respuesta de `POST /api/auth/register` no gana `language`: el contrato de la tarea no lo pide, y
  el idioma se lee con `GET /api/users/me`.
- Traducir las categorías que no son de respaldo al cambiar de idioma (decisión del epic).

## Impact

- **Base**: `schema.sql`, `seed.sql`, un update nuevo en `docs/database/update/` que modifica tablas
  (reinicia los datos locales; en producción va antes de desplegar la app), `test-data.sql` y
  `demo-data.sql`.
- **Código** (`core/`): el dominio del usuario y del alta, `UserUseCase`, `AuthUseCase`,
  `UserR2dbcAdapter`, `UserController`, `AuthController` y sus DTOs.
- **API**: campo nuevo en el perfil y en el parche (ítem 3 del riesgo), cabecera `Accept-Language` en
  los dos registros. `docs/api/usuarios.md`, `docs/api/auth.md` y `contrato-api.md`.
- **Docs**: `docs/database/modelo-datos.md`.
- **Bruno**: requests nuevos en `bruno/users/` y `bruno/auth-google/`, y su réplica en
  `bruno-personal/`.
