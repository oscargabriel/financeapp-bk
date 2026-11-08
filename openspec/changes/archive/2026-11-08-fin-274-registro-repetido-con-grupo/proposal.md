# Proposal

Origen: FIN-274 (`Error`), del epic FIN-11 «Asistente y Telegram». Salió de la verificación manual de
FIN-272 contra Gemini (`gemini-3.5-flash-lite`).

## Why

Con un grupo recordado que ya tiene «almuerzo 20 mil» y «zapatos 300 mil» en la Mastercard a 3 cuotas,
reenviar «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard» responde
`NEEDS_CLARIFICATION` «Dime qué cambiar…» (18 de 18) en vez de registrar dos gastos nuevos. El modelo
empareja el mensaje con los pendientes de la lista y lo lee como el estado que el usuario quiere para
ellos: llama `corregir_movimiento` con datos que ya tienen, y el back responde pidiendo qué cambiar. El
usuario que repite un gasto, el mismo almuerzo de ayer, no puede registrarlo mientras el grupo siga
recordado. La causa está en `design.md`.

## What Changes

- Cuando, con un grupo recordado, la respuesta del modelo a un mensaje de texto termina en la aclaración
  «Dime qué cambiar…» (las correcciones no cambian nada y no hay confirmaciones ni descartes), el
  asistente vuelve a interpretar el mismo mensaje sin el grupo. Si entonces el modelo registra, se
  atiende como un alta: grupo nuevo, el anterior sigue pendiente sin cambios y el recordado pasa a ser el
  nuevo. Si no registra, la respuesta sigue siendo «Dime qué cambiar…», como hoy.
- El stub del asistente aprende a responder distinto con grupo y sin grupo, para que `bruno/` ejerza
  las dos ramas.
- `docs/api/asistente.md` y la sección *Corregir el grupo contra Gemini* de
  `docs/verificaciones-manuales.md` describen el registro repetido.
- Ni el prompt (`grupo-recordado.txt`, `instrucciones.txt`) ni `funciones.json` cambian.

Decisiones del epic que aplica:

- «Después de registrar, el asistente recuerda el grupo… El grupo se olvida… con un alta nueva por ese
  canal…» (06-11-2026): el registro repetido es un alta nueva y reemplaza el grupo recordado.
- «Un movimiento queda pendiente porque no se ha confirmado» (13-10-2026): el grupo anterior no se toca,
  sus movimientos siguen en Pendientes.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: un requirement nuevo, *Repetir un registro con el grupo recordado*.

## Fuera de alcance

- **El registro repetido sobre un grupo ya corregido** («el 2 por 5.000» y después el registro original
  otra vez, que dio «Corregí el movimiento 2.» y devolvió el 2 a 300.000). Es el mismo mecanismo, pero
  la llamada sí cambia un dato y el back no puede distinguirla de una corrección real («el 2 por
  300.000»). Ningún criterio del issue lo cubre. Si se quiere resolver, va en una tarea nueva.
- Cambiar el prompt para el caso: el antecedente de FIN-269 (una viñeta «una foto, un audio o un gasto
  descrito es siempre un movimiento nuevo», 0 de 9) mostró que una regla de texto no basta (`design.md`,
  decisión 1).
- Fuera de alcance del epic que roza el change: los botones por movimiento en Telegram (06-11-2026).

## Impact

- `ia/application/usecase/AssistantUseCase` (`atender`, `ejecutar`, `recordar`) y su test.
- `ia/infrastructure/adapter/out/assistant/StubAssistantAdapter` y su test.
- `bruno/assistant/`: una secuencia nueva de requests con el stub.
- `docs/api/asistente.md`, `docs/verificaciones-manuales.md`.
- Una llamada más a Gemini, solo cuando la respuesta con grupo termina en «Dime qué cambiar…».
- Sin cambios de esquema, de endpoints ni de contrato de respuesta.
