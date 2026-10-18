# Proposal

Origen: FIN-137, del epic FIN-11 (Asistente y Telegram). Surgió al probar el bot en producción en
FIN-134 (17-10-2026): la foto de una captura con varios productos quedó como un solo gasto con el
total.

## Why

Hoy de cada comprobante sale un solo gasto con el monto total (regla 10 de
`asistente/instrucciones.txt`). El usuario quiere ver en qué se le fue la plata de una compra: cada
producto con su monto y su categoría, sin tener que dictarlos uno por uno.

## What Changes

- La instrucción del modelo pide un `crear_movimiento` por producto de cada recibo, con su monto, su
  descripción y su categoría (la del recibo si para el producto no encaja ninguna). Las líneas
  repetidas del mismo producto van juntas («Empanada ×2», 10000); un descuento se resta del producto
  al que corresponde, también cuando el recibo lo pone como una línea del mismo producto con valor
  negativo, y uno global se reparte en proporción; propina, domicilio e impuestos que no están en el
  precio van como movimientos propios.
- `crear_movimiento` recibe tres argumentos opcionales para los productos de un recibo: `recibo` (el
  número del comprobante dentro del mensaje), `total_recibo` (el total que muestra, si se ve) y
  `categoria_recibo`.
- **El back cuadra cada recibo**: si los productos de un `recibo` suman menos que su `total_recibo`,
  agrega después del último un gasto «Otros» por la diferencia, con la cuenta y la fecha del primer
  producto y la categoría del recibo, y el grupo suma el total. Sin total, o si los productos suman
  igual o más, se registran tal como se leyeron.
- Un comprobante sin productos (voucher de datáfono, foto de solo el total) o un mensaje que pide
  solo el total («sin separar», «solo el total») sigue saliendo como un gasto con el total.
- Varios recibos en un mensaje se separan cada uno, todos en el mismo grupo pendiente, que se
  confirma o se descarta junto. La cuenta, el texto y la nota de voz valen para todos.
- La conversación de una aclaración (FIN-136) guarda los tres argumentos nuevos, y el «Otros» se
  vuelve a calcular al completarla.
- `docs/api/asistente.md` y la verificación manual contra Gemini
  (`docs/verificaciones-manuales.md`) describen la regla nueva.

El endpoint, el cuerpo y la forma de la respuesta no cambian: cambia cuántos elementos trae
`group.transactions` a partir de una foto. Aplica igual al bot y al chat web, que usan el mismo
asistente.

Decisiones del epic FIN-11 que aplica:

- Un recibo se separa siempre: un movimiento por producto, en el mismo grupo. Sale un solo gasto
  con el total si el usuario lo pide o si el comprobante no detalla productos (17-10-2026).
- Cada producto lleva su categoría; si no encaja ninguna, la del recibo (17-10-2026).
- Líneas repetidas agrupadas, descuentos restados (también la línea negativa del supermercado), el
  global en proporción, y propina, domicilio e impuestos aparte (17-10-2026).
- Con el total visible y los productos sumando menos, la diferencia va en «Otros»; sin total, o con
  los productos sumando más, se registran tal como se leyeron; una foto de solo el total da un gasto
  con el total (17-10-2026).
- Un mensaje puede traer varios movimientos, que se confirman o se descartan juntos (13-10-2026), y
  hasta N imágenes con texto y una nota de voz (16-10-2026).
- La cuenta nunca sale de la imagen; la conversación de la aclaración guarda lo que entendió el
  modelo, nunca fotos ni audio (13-10-2026 y 17-10-2026).

Aclarado en la sesión de propuesta (18-10-2026): el «Otros» lo calcula el back, no el modelo, para
que la suma sea exacta y se pueda probar sin Gemini.

## Fuera de alcance

- Video y álbumes de varias fotos en Telegram (fuera de alcance del epic).
- Que el back agrupe líneas repetidas o reparta descuentos: lo decide el modelo leyendo el recibo;
  el back solo cuadra contra el total.
- Guardar el recibo o un vínculo entre los movimientos de un mismo comprobante: los productos son
  movimientos sueltos del grupo, y el grupo deja de existir al confirmarse.
- Cambiar cómo el bot muestra un registro largo: ya lo recorta a 4096 caracteres con «y N más»
  (FIN-61).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: un recibo se registra por producto, el back agrega «Otros» hasta el total, y
  `crear_movimiento` recibe `recibo`, `total_recibo` y `categoria_recibo`. Cambian *Varios
  movimientos en un mensaje* y *Lo que recibe el modelo con un archivo*, y se agregan *Un
  movimiento por producto del recibo* y *Lo que falta para el total del recibo*.

## Impact

- `ia/`: `asistente/instrucciones.txt`, `asistente/funciones.json`, `AssistantDecision.CrearMovimiento`,
  `FuncionesDelAsistente` y `AssistantUseCase`. `GeminiAssistantAdapter` y `StubAssistantAdapter`
  no cambian: los dos traducen con `FuncionesDelAsistente`.
- La tabla `finance.assistant_conversations` no cambia: `movements` es `jsonb` y una fila guardada
  antes del despliegue se lee con los argumentos nuevos en `null`.
- `bruno/assistant/`: requests nuevos con el stub; `bruno-personal/asistente/`: un recibo real.
- `docs/api/asistente.md` y `docs/verificaciones-manuales.md`.
- Sin dependencias nuevas, sin cambios de esquema ni de configuración.
