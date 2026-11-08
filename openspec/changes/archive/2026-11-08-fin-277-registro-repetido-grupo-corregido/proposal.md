# Proposal

Origen: FIN-277 (`Error`), del epic FIN-11 «Asistente y Telegram». Surgió en FIN-274, que lo dejó fuera
de alcance; lo reprodujo el `probador` de FIN-272 contra Gemini.

## Why

Con un grupo recordado de «almuerzo 20 mil» y «zapatos 300 mil» en la Mastercard y el 2 ya corregido a
5.000, reenviar «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard» responde
`UPDATE_TRANSACTIONS` «Corregí el movimiento 2.» y devuelve el 2 a 300.000, en vez de registrar dos
gastos nuevos. Es el mecanismo de FIN-274: el modelo lee el registro repetido como el estado que el
usuario quiere para los pendientes. Pero esta vez la corrección sí cambia un dato, y el back no puede
distinguirla de «el 2 por 300.000». El usuario eligió (08-11-2026) que, ante esa duda, el asistente
**pregunte** en vez de decidir: ni registrar a ciegas ni deshacer en silencio una corrección.

## What Changes

- Cuando, con un grupo recordado, el modelo responde con **al menos una corrección que cambia algún
  dato**, con o sin confirmaciones y descartes, el asistente no la atiende todavía. Vuelve a interpretar
  el mensaje sin el grupo ni la aclaración pendiente. Si entonces el modelo registra **los mismos gastos
  del grupo** (cada descripción coincide con la de un pendiente), responde `NEEDS_CLARIFICATION`
  preguntando si los registra como nuevos o qué quiere corregir, y no escribe nada, tampoco las
  confirmaciones. Si no, o si la segunda lectura falla, la respuesta se atiende como hoy.
- La pregunta se guarda como la aclaración de un alta (FIN-136), con los gastos que entendió la segunda
  interpretación, y **el grupo sigue recordado**. A la respuesta la atiende el mecanismo de siempre:
  «sí, regístralos» completa el alta con un grupo nuevo, y el anterior queda como estaba. «El 2 por
  300.000» no responde la aclaración, así que se atiende como mensaje nuevo y corrige el grupo.
- Un log `DEBUG` en `GeminiAssistantAdapter` guarda el nombre y las claves de cada llamada del modelo,
  sin sus valores. Con él, el primer grupo de `tasks.md` midió contra Gemini la primera señal propuesta
  («las correcciones nombran cada pendiente con descripción y monto»): se cumplió 0 de 15. Ante el registro
  repetido, el modelo corrige una parte, corrige todo o además confirma sin que se lo pidan. Por eso el
  usuario eligió (08-11-2026) reinterpretar toda corrección que cambia algo, y aceptó una llamada más por
  cada corrección real. La primera verificación manual mostró que sin el grupo Gemini lee «el 2 por
  5.000» como un gasto nuevo, y el usuario eligió exigir que lo registrado coincida con el grupo.
- El stub del asistente sirve tal como quedó en FIN-274 (`--- sin grupo ---`): `bruno/` ejerce la
  pregunta y sus dos respuestas.
- `docs/api/asistente.md` y *Corregir el grupo contra Gemini* de `docs/verificaciones-manuales.md`
  describen la pregunta.
- Ni el prompt ni `funciones.json` cambian.

Decisiones del epic que aplica:

- «Después de registrar, el asistente recuerda el grupo… El grupo se olvida… con un alta nueva por ese
  canal…» (06-11-2026): la pregunta todavía no es un alta, así que no olvida el grupo. Si el usuario
  confirma, el alta nueva lo reemplaza.
- «El asistente recuerda la aclaración que pidió hasta registrar… La conversación se olvida… cuando el
  mensaje siguiente no responde la aclaración» (17-10-2026): la pregunta es esa aclaración.
- «Un movimiento queda pendiente porque no se ha confirmado» (13-10-2026): el grupo anterior no se toca.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: dos requirements nuevos, *Preguntar ante un registro repetido sobre un grupo corregido* y
  *La respuesta a la pregunta del registro repetido*. *Repetir un registro con el grupo recordado* pasa a
  *Repetir un registro sin cambios con el grupo recordado*, porque su escenario «Una corrección que cambia
  algo no se reinterpreta» deja de ser cierto. Se modifica *Cuándo se olvida el grupo*, porque la
  pregunta no lo olvida.

## Fuera de alcance

- Botones «Registrar» / «Corregir» para la pregunta, en Telegram o en el chat web: la respuesta va por
  texto. Los botones por movimiento en Telegram están fuera de alcance del epic (06-11-2026).
- La copia de `docs/api/asistente.md` en el front: la trae FIN-276, que este change también bloquea.

## Impact

- `ia/application/usecase/AssistantUseCase` (`atender`, `recordar`, un método nuevo para la señal) y su
  test.
- `ia/infrastructure/adapter/out/assistant/GeminiAssistantAdapter` (`decision`): un log `DEBUG` con los
  nombres y las claves de las llamadas.
- `messages.properties` y `messages_en.properties`: el texto de la pregunta.
- `bruno/assistant/`: una secuencia nueva con el stub.
- `docs/api/asistente.md`, `docs/verificaciones-manuales.md`.
- Una llamada más a Gemini en cada corrección que cambia algo. Una corrección real que sin el grupo se lee
  como gasto («el almuerzo por 25 mil y los zapatos por 280 mil») recibe la pregunta de más.
- Sin cambios de esquema, de endpoints ni de la forma de la respuesta.
