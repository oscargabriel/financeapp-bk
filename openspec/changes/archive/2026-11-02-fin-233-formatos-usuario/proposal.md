# Proposal

Origen: FIN-233, del epic FIN-232 (Preferencias del usuario: tema, idioma y formatos).

## Why

`finance.users` guarda `language` y `docs/api/usuarios.md` lo expone, pero las fechas y los montos no
tienen preferencia propia: hoy siguen al idioma. El front, el bot, el asistente y el PDF necesitan una
referencia guardada por usuario para mostrarlos como cada quien eligió. Este change la guarda y la
expone; las demás tareas del epic la consumen.

Decisiones del epic que aplica (todas del 02-11-2026):

- El API sigue enviando y recibiendo las fechas y los montos igual que hoy: el formato solo se aplica
  al mostrarlos.
- La BD guarda solo la referencia del formato (`dmy`, `dot-comma`) en `users`, como `language`. Se lee
  y se cambia por `/api/users/me`.
- Un usuario nuevo arranca con `dmy` y su separador sale del idioma del registro: `es` usa `dot-comma`,
  `en` usa `comma-dot`. Después son independientes: cambiar el idioma no cambia el formato.

## What Changes

- `finance.users` gana `date_format` y `number_format`, con sus `CHECK`. Los usuarios existentes quedan
  en los valores por defecto, `dmy` y `dot-comma`, sin migrarlos. Un update nuevo lo aplica, y modifica
  tablas: reinicia los datos locales y va antes de desplegar la app.
- `GET /api/users/me` y las respuestas de `PATCH /api/users/me` y `DELETE /api/users/me/telegram`
  agregan `dateFormat` y `numberFormat`, que nunca vienen en `null`.
- `PATCH /api/users/me` acepta los dos como opcionales; cada uno solo es un parche válido. Se normalizan
  como `language`, y un valor fuera del catálogo responde 400 `VALIDATION_ERROR` en su campo sin guardar
  nada.
- `POST /api/auth/register` y `POST /api/auth/google/register` guardan `dmy` y el separador según el
  idioma del alta. Sus respuestas no cambian.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `usuarios`: la forma del perfil, el parche y su formato incluyen los dos campos; requisitos nuevos
  para cambiarlos, para su independencia del idioma y para su valor en las altas.

## Fuera de alcance

- Aplicar los formatos en el bot, el `message` del asistente y el PDF: son FIN-236 y FIN-237.
- Mostrarlos en el front y su ventana de Preferencias: FIN-234, FIN-235 y FIN-238. La copia del contrato
  en el front es FIN-239.
- El tema, que sigue solo en el navegador (decisión del epic).
- Sugerencias, reporte de problemas y contacto: fuera de alcance del epic.

## Impact

- **Base:** `docs/database/schema.sql`, `docs/database/modelo-datos.md` y
  `docs/database/update/20261102_01_formatos_del_usuario.sql`. El `## Riesgo` del issue nombra este ítem.
- **API:** `docs/api/usuarios.md`, `docs/api/auth.md` y `docs/api/contrato-api.md`. Es aditivo: lo
  consumen FIN-235, FIN-236 y FIN-237.
- **Código:** módulo `core`: dominio, `UserUseCase`, `AuthUseCase`, `UserR2dbcAdapter` y los DTO del
  perfil.
- **Colecciones:** `bruno/users/`, `bruno/auth-google/` y `bruno-personal/perfil/`.
