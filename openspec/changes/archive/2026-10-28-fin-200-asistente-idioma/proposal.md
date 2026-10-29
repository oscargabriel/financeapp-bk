## Why

Origen: FIN-200, del epic FIN-187 (Idioma: español e inglés). Desde FIN-188 cada usuario guarda su
idioma (`es`/`en`), pero el asistente sigue en español: `instrucciones.txt` le dice al modelo que
recibe «mensajes en español», y todos los `message` que arma `AssistantUseCase` (registros,
aclaraciones, consultas, saldo, no soportado, los errores del alta) están escritos en español, con los
montos en `es-CO`. Un usuario en inglés recibe al asistente en otro idioma que el resto de la app.

Decisiones del epic que aplica:

- El asistente responde en el idioma guardado del usuario, en el chat web y en Telegram, y entiende
  mensajes escritos en cualquier idioma (28-10-2026). Reemplaza la del 26-10-2026 en Fuera de
  alcance, que lo dejaba en español; con ella cae también la decisión 8 del design de FIN-189
  («El asistente sigue en español»).
- Los datos no se traducen: la descripción de un movimiento y los nombres de cuentas y categorías
  salen tal como están (28-10-2026).
- Los montos del `message` siguen el formato del idioma, `es-CO` o `en-US` (28-10-2026).
- El idioma se guarda en el usuario (26-10-2026): manda la configuración, no el idioma del mensaje.

El contrato de la tarea se aplica sin cambios: `POST /api/assistant/messages` mantiene su forma, y
solo `message` cambia de idioma.

## What Changes

- El asistente lee el idioma guardado del usuario en cada mensaje, por los dos canales, y arma
  `message` en ese idioma: registro, aclaraciones (también las que vienen de un error del alta),
  resumen de movimientos, resumen de saldo y no soportado.
- Los montos de `message` salen en `es-CO` para `es` y en `en-US` para `en`.
- Los textos del asistente pasan a `messages.properties` / `messages_en.properties` con claves
  `asistente.…`; los españoles quedan idénticos a los de hoy.
- El «Otros» que cuadra un recibo se describe en el idioma del usuario: «Otros» en `es`, «Other» en
  `en`. Es un texto que escribe el sistema al registrar, no un dato del usuario.
- `instrucciones.txt` deja de decir «mensajes en español»: el modelo recibe mensajes en cualquier
  idioma y copia la descripción con las palabras del usuario, sin traducirla.
- En Telegram, las aclaraciones y el no soportado que el bot reenvía tal cual salen en el idioma del
  usuario vinculado por el mismo camino; el resto de los textos del bot es FIN-201.
- `docs/api/asistente.md`, su fila de `contrato-api.md`, `bruno/assistant/` con un usuario en inglés,
  y un registro nuevo contra Gemini en `docs/verificaciones-manuales.md`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: requisito nuevo del idioma de `message` y de sus montos, y de que el idioma del
  mensaje no cambia lo que se entiende; el de lo que falta para el total del recibo nombra el
  «Other» en inglés.

## Fuera de alcance

- Los textos fijos del bot de Telegram (registro, saldo, movimientos, vincular, botones): FIN-201.
- La copia del contrato en el front: FIN-203.
- Traducir descripciones, cuentas o categorías ya guardadas, o el texto que el usuario escribe.
- Elegir el idioma de la respuesta por el idioma del mensaje: se descartó en el epic.
- Renombrar `TextoDeErrorPort`, que ahora resuelve también textos que no son errores.

## Impact

- `ia`: `AssistantUseCase`, un puerto de salida nuevo para el idioma del usuario y su adapter R2DBC,
  `instrucciones.txt`.
- `src/main/resources/messages.properties` y `messages_en.properties`.
- Tests: `AssistantUseCaseTest`.
- `bruno/assistant/` y `bruno-personal/`, `docs/api/asistente.md`, `docs/api/contrato-api.md`,
  `docs/verificaciones-manuales.md`.
- Sin cambios de esquema, de forma del API ni de configuración.
