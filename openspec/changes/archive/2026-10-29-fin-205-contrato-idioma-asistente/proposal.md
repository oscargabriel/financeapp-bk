# Proposal

Origen: FIN-205, del epic FIN-187 (Idioma: español e inglés). Surgió en FIN-203, al sincronizar en el
front la copia de `docs/api/`.

## Why

FIN-200 dejó `docs/api/asistente.md` y la fila de `POST /api/assistant/messages` del índice diciendo
que el `message` sale en el idioma guardado del usuario, pero `docs/api/generalidades.md` sigue
diciendo que sale en español: el contrato se contradice, y el front lo copia tal cual. Además,
`docs/api/telegram.md` remite a la spec `telegram` para los textos en inglés del bot, y esa spec vive
en `openspec/`, que no viaja con la copia del front.

Aplica estas decisiones del epic:

- El asistente responde en el idioma guardado del usuario, en el chat web y en Telegram (28-10-2026).
- Los textos fijos del bot siguen el idioma del usuario vinculado, o el `language_code` de Telegram
  en un chat sin vincular (28-10-2026).
- Los montos del `message` del asistente siguen el formato del idioma (28-10-2026).

## What Changes

- `docs/api/generalidades.md`, sección *El idioma de `description`*: la viñeta que dice que el
  `message` del asistente sigue en español pasa a decir que sale en el idioma guardado del usuario y
  remite a [`POST /api/assistant/messages`](asistente.md#post-apiassistantmessages) para el detalle.
- `docs/api/telegram.md`: una sección nueva, *Textos en inglés*, al final del archivo, con la tabla
  español → inglés de los textos fijos del bot, copiada del requisito *Los textos del bot en inglés*
  de `openspec/specs/telegram/spec.md`. El párrafo *Idioma de las respuestas* deja de remitir a la
  spec y enlaza esa sección. Una tabla aparte, y no una columna inglesa en cada tabla, porque las
  tablas del archivo ya tienen tres o cuatro columnas de texto largo y la spec ya agrupa los textos
  así.
- Ningún otro archivo de `docs/api/` dice que el `message` sale en español (comprobado con
  `Select-String` sobre la carpeta). La línea 7 de `contrato-api.md` nombra `openspec/specs/` solo
  para explicar cómo se llaman los archivos: no remite a ella información que el consumidor
  necesite, así que se deja.

No cambia comportamiento: solo el contrato escrito, para que diga lo que el código ya hace.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: `skip_specs: true`.

## Fuera de alcance

- Cambiar los textos del bot o del asistente: la tabla copia los de la spec tal como están.
- Sincronizar la copia del front (`npm run sincronizar-contrato`): se hace desde `financeapp-fr`.

## Impact

- `docs/api/generalidades.md`, `docs/api/telegram.md`. Sin código, sin `bruno/` ni base.
