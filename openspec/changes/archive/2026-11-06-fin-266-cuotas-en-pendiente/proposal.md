## Why

Origen: FIN-266, del epic FIN-11 (Asistente y Telegram). Al probar el bot con la foto de un recibo
pagado con tarjeta, el usuario no tenía cómo decir que la compra iba a cuotas: un pendiente es siempre
un gasto a una cuota, y la compra en cuotas solo se crea con `POST /api/installment-purchases`. Este
change deja que un gasto pendiente de tarjeta guarde su número de cuotas y que, al aprobarlo, quede
como compra en cuotas. Es la base de FIN-267 (el asistente pide las cuotas) y de FIN-268 (Pendientes
de la web las muestra y las cambia).

Decisiones de FIN-11 que aplica:

- «Un gasto pendiente en tarjeta de crédito guarda su número de cuotas, de 1 a 48; 1 es lo de hoy, un
  gasto normal. Al confirmarlo, en el chat o en Pendientes de la web, queda como compra en cuotas con
  las reglas de `cuotas.md`» (06-11-2026).
- «Un movimiento queda pendiente porque no se ha confirmado, no por su origen» (13-10-2026): las
  cuotas valen para cualquier gasto pendiente propio, no solo para lo que registra el asistente.

## What Changes

- `transactions` gana `planned_installment_count` (`smallint`, nullable, sin default) con
  `ck_transactions_planned_installments`: `NULL`, o un gasto `PENDING` con 2 a 48. Entra por un
  `update/` aditivo que no toca las filas existentes, y en `schema.sql`.
- `PATCH /api/transactions/{id}` acepta `plannedInstallmentCount` (1 a 48; 1 lo deja en una cuota).
  Responde 400 `VALIDATION_ERROR` en `plannedInstallmentCount` si el movimiento resultante no es un
  gasto pendiente propio en una tarjeta `CREDIT` con día de corte y de pago, con fecha pasada o de
  hoy y con un monto que alcance para una unidad mínima de capital por cuota; también cuando el parche
  deja un pendiente con cuotas en algo que no las admite sin mandar `plannedInstallmentCount: 1`.
- Toda respuesta de un movimiento (alta, `PATCH`, pendientes, aprobación, grupo, lote) trae
  `plannedInstallmentCount`, `null` salvo en un pendiente con cuotas.
- Aprobar uno, en lote o el grupo un pendiente con cuotas crea, en la misma transacción, una compra en
  cuotas con la cuenta, la categoría, el monto, la descripción y `purchaseDate` el día de `occurredAt`
  en la zona del usuario, con fechas, interés y cupo como `POST /api/installment-purchases`. El
  pendiente pasa a ser la cuota 1 con el mismo `id`, y la respuesta trae esa cuota en su lugar.
- Si al aprobar la tarjeta ya no tiene día de corte o de pago: 409 `INVALID_STATE` en
  `plannedInstallmentCount`, y el movimiento sigue pendiente (en el lote, en su `failed`; en el grupo,
  `[i].plannedInstallmentCount`).
- Rechazar un pendiente con cuotas lo borra sin dejar compra (comportamiento de hoy, con escenario).
- Contrato en `docs/api/transacciones.md`, `docs/api/cuotas.md` y la fila de `PATCH` en
  `contrato-api.md`; modelo en `docs/database/modelo-datos.md`; requests nuevos en `bruno/` y su
  réplica en `bruno-personal/`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `transacciones`: el parche acepta `plannedInstallmentCount` con sus reglas; la respuesta de un
  movimiento lo trae; aprobar uno, el grupo o el lote convierte un pendiente con cuotas en la cuota 1
  de una compra nueva, o responde 409 si la tarjeta perdió sus días.
- `cuotas`: una compra en cuotas también nace al aprobar un pendiente con cuotas, con las reglas de
  fechas, capital, interés y cupo del alta.

## Fuera de alcance

- Que el asistente entienda «a 3 cuotas» y lo guarde en el pendiente: FIN-267.
- Mostrar y cambiar las cuotas en Pendientes de la web: FIN-268.
- Corregir cuotas por número desde el chat: FIN-269.
- Juntar un recibo en una sola compra en cuotas por el total (fuera de alcance de FIN-11, 06-11-2026).
- Un gasto a 1 cuota sigue siendo un gasto normal, también en una tarjeta que cobra interés a 1 cuota
  (fuera de alcance de FIN-11, 06-11-2026): `plannedInstallmentCount: 1` guarda `NULL`.
- Dar cuotas en el alta (`POST /api/transactions`) o al aprobar con cuerpo: el contrato solo abre el
  `PATCH`.
- Compartir una compra en cuotas: un pendiente compartido no admite `PATCH`, y una compra en cuotas no
  se comparte (spec `cuotas`).

## Impact

- Base: columna y restricción nuevas en `finance.transactions` (`schema.sql` y
  `docs/database/update/`). Un update que modifica tablas reinicia los datos locales; en Neon se aplica
  antes de desplegar la app, es aditivo y no reescribe filas.
- API: campo nuevo en el `PATCH` y en toda respuesta de un movimiento; respuesta distinta al aprobar
  un pendiente con cuotas (`installment` lleno, `amount` y `occurredAt` de la cuota 1). Consumidores:
  el front (FIN-268) y el módulo `ia`, que aprueba por el puente.
- Riesgo (del issue): ítem 1, la columna nueva por `update/`; ítem 3, el campo nuevo en `PATCH` y la
  respuesta distinta al aprobar; ítem 4, crear la compra y convertir el pendiente en la misma
  transacción.
- Código: `core/` (DTOs de `PATCH` y de respuesta, `TransactionUseCase` o el caso de uso del parche,
  la aprobación uno a uno, por grupo y en lote, el caso de uso de compras en cuotas y sus adapters
  R2DBC), `docs/`, `bruno/` y `test-data.sql`.
