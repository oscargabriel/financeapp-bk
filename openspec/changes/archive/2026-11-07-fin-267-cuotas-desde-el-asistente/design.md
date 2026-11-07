# Design

## Context

El asistente (`ia`) resuelve las llamadas del modelo y registra todo el mensaje en un lote pendiente
con `PendingMovementPort`; el puente `PendienteDelAsistenteAdapter` lo manda al alta en lote del
core (`CreateTransactionsPort`). Lo que el alta rechaza con `INVALID_INPUT` ya vuelve como
`NEEDS_CLARIFICATION` y se recuerda (`AssistantUseCase.atender` → `descripciones`, `recordar`).

FIN-266 puso las reglas de las cuotas de un pendiente en el `PATCH` (`TransactionUseCase.
ParcheDeMovimiento.validarCuotas`): gasto pendiente, tarjeta con corte y pago
(`ReferenciasDelUsuario.claveSiNoAdmiteCuotas`), unidad mínima por cuota (`PlanDeCompra.
bajoElMinimo`) y sin fecha futura en la zona del usuario (`ZonaDelUsuario`). El alta en lote no
conoce las cuotas: `CreateTransactionCommand` no tiene el campo y `ValidacionDelLote` crea el
`Transaction` con `plannedInstallmentCount` en `null`.

El modelo solo ve los nombres de las cuentas (`AssistantContext.cuentas`), sin su tipo.

## Goals / Non-Goals

**Goals:**
- Que un gasto de tarjeta quede pendiente con sus cuotas desde el primer mensaje, con las mismas
  reglas que el `PATCH`.
- Que la respuesta numere lo registrado, para que FIN-269 y FIN-270 trabajen sobre ese número.

**Non-Goals:**
- Exponer `plannedInstallmentCount` en `POST /api/transactions`.
- Recordar el grupo después de registrar (FIN-269).

## Decisions

### 1. Las reglas de las cuotas las aplica el alta del core, no el asistente

`CreateTransactionCommand` gana `Integer plannedInstallmentCount` y `ValidacionDelLote` lo valida
con 2 o más, con las claves de error del `PATCH` sobre el campo `[i].plannedInstallmentCount`. El
asistente solo valida el formato del argumento (entero de 1 a 48), igual que valida `monto` o
`descripcion`, porque el modelo no pasa por ningún DTO.

Descartado: validar en `ia`. Le haría falta el tipo, los días de la tarjeta, los decimales de la
moneda y la zona del usuario, y copiaría una regla del core que AGENTS.md pide no duplicar fuera de
las lecturas. Con la regla en el alta, el `NEEDS_CLARIFICATION` y la memoria de la aclaración salen
del camino que ya existe.

`CreateTransactionsUseCase` recibe `UserRepositoryPort` y lee la zona con `ZonaDelUsuario.de` solo si
algún elemento trae 2 cuotas o más, como hace `TransactionUseCase.paraLasCuotas`: el alta sin cuotas
no paga una consulta más. La unidad mínima se mide en la moneda del monto recibido, del mapa de
monedas activas que el alta ya lee. Las reglas compartidas con el `PATCH` (la clave de la tarjeta,
el mínimo) se llaman desde las mismas funciones estáticas: no se copian.

### 2. «1» es sin cuotas, y lo resuelve el asistente

El contrato de la tarea dice «fuera de 2 a 48» para la aclaración, y el epic (06-11-2026 y Fuera de
alcance) dice que 1 es un gasto normal. El asistente acepta 1 a 48 y manda `null` con 1: «a 1
cuota» no pide aclarar. 0, 49 o un texto que no es entero sí. Así el core nunca recibe 1 desde el
asistente y no hace falta decidir qué significa en el alta.

### 3. El modelo recibe las tarjetas en una lista aparte

`UserAccount` gana `boolean tarjeta` (la consulta de `AsistenteNombresR2dbcAdapter` agrega
`type = 'CREDIT'`) y `AssistantContext` la lista `tarjetas`, que `instrucciones.txt` muestra en
`{tarjetas}` debajo de las cuentas. Una regla nueva de `instrucciones.txt` dice que `cuotas` va solo
en los gastos de tarjeta, en todos los del mensaje si el usuario no dice a cuál.

Descartado: marcar la tarjeta dentro de la lista de cuentas («Mastercard (tarjeta)»). El modelo copia
el nombre de la lista a `cuenta`, y la marca terminaría en el nombre que se resuelve.

Descartado: que el asistente ignore las cuotas de un gasto que no es de tarjeta. Cuando el usuario
pide «con la Nequi a 3 cuotas», la tarea pide aclarar, y en `ia` no se distinguiría eso de un modelo
que repartió las cuotas de más.

### 4. El número lo pone el asistente en el dominio

`CreatedMovement` gana `int number` y `Integer plannedInstallmentCount`. `AssistantUseCase.crear` los
llena (`i + 1`, en el orden del registro, con el «Otros» ya insertado) y `AssistantMessageResponse`
y `AsistenteDelBotAdapter` solo los copian. El bot deja de contar por su cuenta: `TextosDelBot.
bloque` usa el número del movimiento. FIN-269 guardará ese número con el grupo; si saliera del índice
del DTO, cada consumidor podría numerar distinto.

`RespuestaDelAsistente.Movimiento` gana `Integer numero` y `Integer cuotas`; en la consulta de
movimientos van en `null`.

El «Otros» de un recibo queda sin cuotas (decisión del usuario tras el `code-review` del change). Es
la diferencia entre el total y los productos, a menudo un redondeo: con las cuotas del primer
producto, una diferencia de 0,01 USD a 3 cuotas queda bajo la unidad mínima por cuota, y como el alta
es todo o nada el recibo entero volvería como aclaración de monto mínimo. Heredarlas solo si alcanza
copiaría en `ia` la regla del mínimo, que es del core.

### 5. La aclaración no repite un motivo

`AssistantUseCase.descripciones` junta los textos de los errores del alta con `distinct()`. Con
cuotas, un recibo de cinco productos en una tarjeta sin días daría cinco veces el mismo motivo. El
cambio vale para cualquier error del alta: hoy dos movimientos con la misma categoría borrada
también lo repetían, y no hay un caso en que la repetición diga algo.

### 6. La conversación guardada lleva las cuotas

`AssistantDecision.CrearMovimiento` gana `String cuotas`; `FuncionesDelAsistente.movimiento` y
`argumentos` lo traducen como `cuotas`, así que la aclaración recordada (JSON en
`AsistenteConversacionR2dbcAdapter`) y el `completar` del stub lo conservan. Una conversación guardada
antes del despliegue no trae el campo y se lee con `null`: vence a los 10 minutos.

## Risks / Trade-offs

- [El modelo pone `cuotas` en un gasto que no es de tarjeta] → el alta lo rechaza y el usuario
  recibe el motivo; la regla de `instrucciones.txt` y la lista de tarjetas lo hacen raro. Se prueba
  con el modelo real en las verificaciones manuales.
- [Una consulta más en el alta] → solo cuando algún elemento trae cuotas.
- [`CreateTransactionCommand` crece un campo que la web no usa] → `CreateTransactionRequest` manda
  `null`; el campo no está en el request, así que no cambia el contrato de `POST /api/transactions`.
