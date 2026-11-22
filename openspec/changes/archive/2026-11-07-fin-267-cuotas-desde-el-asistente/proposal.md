## Why

FIN-267, del epic FIN-11 (Asistente y Telegram). Hoy el asistente registra todo gasto de tarjeta a
una sola cuota: el usuario manda la foto de una factura con «con la Mastercard a 3 cuotas» y no hay
cómo dejarlo en cuotas antes de confirmar. FIN-266 ya guarda el número de cuotas en el pendiente
(`plannedInstallmentCount`) y lo vuelve compra en cuotas al aprobarlo; falta que el asistente lo
llene desde el mensaje. La respuesta además no numera lo registrado, y el bot numera la lista por su
cuenta: FIN-269 y FIN-270 van a corregir y confirmar «por número», así que el número tiene que salir
del back.

Decisiones del epic que aplica:

- 06-11-2026 — Un gasto pendiente en tarjeta de crédito guarda su número de cuotas, de 1 a 48; 1 es
  un gasto normal. Al confirmarlo queda como compra en cuotas (ya lo hace FIN-266).
- 06-11-2026 — Las cuotas se dicen en el primer mensaje («con la Mastercard a 3 cuotas»). Sin número
  de movimiento aplican a todos los gastos del grupo en tarjeta de crédito, cada uno como su propia
  compra.
- 06-11-2026 — El bot muestra las cuotas con la línea «Cuotas: 3».
- 17-10-2026 (FIN-136) — La aclaración de un alta se recuerda hasta registrar: la de unas cuotas que
  no se pueden aplicar también.

## What Changes

- `crear_movimiento` recibe el argumento opcional `cuotas`. El asistente lo valida como un entero de
  1 a 48 (otra cosa pide aclarar); 1 o ausente dejan el gasto sin cuotas.
- El modelo recibe la lista de las tarjetas de crédito del usuario, para poner `cuotas` solo en los
  gastos de tarjeta cuando el mensaje no dice a cuál movimiento aplican.
- El «Otros» que el asistente agrega a un recibo queda sin cuotas: es un saldo de redondeo que puede
  quedar bajo el mínimo por cuota, y el alta todo o nada rechazaría el recibo entero.
- El alta en lote del core acepta las cuotas del pendiente y aplica las mismas reglas que el `PATCH`
  de FIN-266: solo un gasto pendiente, en una tarjeta con día de corte y de pago, con un monto que
  alcance para la unidad mínima por cuota y sin fecha futura. Lo que rechace llega al asistente como
  hoy llega cualquier error del alta: `NEEDS_CLARIFICATION` con el motivo, recordada.
- La aclaración que junta los errores del alta deja de repetir un mismo motivo: con un recibo de
  cinco productos en una tarjeta sin días, el motivo sale una vez.
- `group.transactions[]` trae `number` (desde 1, el lugar en la lista del registro) y
  `plannedInstallmentCount` (`null` sin cuotas).
- `message` dice las cuotas de los gastos que tienen más de una («… a 3 cuotas»).
- El bot numera la lista de «Registré N movimientos sin confirmar» con `number` y agrega «Cuotas: 3»
  («Installments: 3») a los que tienen más de una.
- Contrato: `docs/api/asistente.md`, `docs/api/telegram.md` y la fila de `contrato-api.md`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: el alta acepta cuotas, la respuesta numera y trae las cuotas, y el mensaje las dice.
- `telegram`: la lista de lo registrado usa el número de la respuesta y muestra las cuotas.

## Impact

- `ia`: `AssistantDecision.CrearMovimiento`, `NewMovement`, `CreatedMovement`, `UserAccount`,
  `AssistantContext`, `AssistantUseCase`, `FuncionesDelAsistente`, `GeminiAssistantAdapter`,
  `AsistenteNombresR2dbcAdapter`, `AssistantMessageResponse`, `funciones.json`,
  `instrucciones.txt`.
- `core`: `CreateTransactionCommand` (campo nuevo, `null` desde `POST /api/transactions`),
  `ValidacionDelLote` y `CreateTransactionsUseCase` (lee la zona del usuario solo si algún elemento
  trae cuotas).
- `puente`: `PendienteDelAsistenteAdapter`, `AsistenteDelBotAdapter`.
- `telegram`: `RespuestaDelAsistente.Movimiento`, `TextosDelBot`.
- `messages.properties` y `messages_en.properties`: la frase del gasto en cuotas, la aclaración del
  número de cuotas y el rótulo del bot.
- `bruno/assistant/` y `bruno-personal/`.
- Sin cambios de esquema: la columna es de FIN-266.

## Fuera de alcance

- Corregir las cuotas después de registrar, por número o sin él: FIN-269.
- Confirmar o descartar por número una parte del grupo: FIN-270.
- El chat web y Pendientes de la web: FIN-271 y FIN-268.
- Juntar un recibo en una sola compra en cuotas por el total (fuera de alcance del epic).
- Un gasto a 1 cuota sigue siendo un gasto normal, también en una tarjeta que cobra interés a 1
  cuota (fuera de alcance del epic).
- `POST /api/transactions` no expone `plannedInstallmentCount`: el campo nuevo del comando solo lo
  llena el asistente.
