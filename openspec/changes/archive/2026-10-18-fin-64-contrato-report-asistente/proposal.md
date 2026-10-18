# Proposal

Origen: FIN-64, del epic FIN-11 (Asistente y Telegram). Surgió el 13-10-2026 al proponer FIN-63,
revisando qué consumidores comparten la forma de `GET /api/reports/transactions`.

## Why

`docs/api/asistente.md` dice que `LIST_TRANSACTIONS` trae `report` «con la forma de
`GET /api/reports/transactions`», y no es así: el asistente devuelve un reporte liviano desde FA-148.
FIN-115 (el chat flotante del front) depende de este issue porque va a pintar `report` leyendo ese
contrato, y con la forma equivocada buscaría campos que no llegan.

El mismo error está en la fila de al lado: `GET_BALANCE` dice traer `balance` «con la forma de
`GET /api/reports/balance`», pero el asistente lo devuelve plano (`income`, `expense`, `net`,
`allTimeNet`) en vez de anidado en `period` y `allTime`, y sus cuentas no traen `id`, `type`,
`creditLimit` ni `availableCredit`. Se corrige en el mismo change porque el chat del front lee las
dos filas y el arreglo es el mismo.

La decisión del epic que aplica es la del 16-10-2026: el chat web usa el mismo
`POST /api/assistant/messages` que el bot, así que su contrato es el que lee el front.

## What Changes

- `docs/api/asistente.md`: la tabla de intents deja de remitir a `/reports` para `report` y
  `balance`, y describe la forma real de cada uno con un ejemplo JSON y la tabla de sus campos.
  Lo que la tabla dice que coincide con `/reports` se mantiene: los totales y la lista son los
  mismos valores, en otra forma.
- La descripción de `report` dice lo que el código hace y el contrato no menciona: los totales van
  en la moneda base del usuario y la lista en la moneda de cada movimiento; una transferencia sale
  en la lista con su cuenta de origen en `account` y `category` en `null`, y no suma a `income` ni
  a `expense`; la lista va del más reciente al más antiguo y deja fuera lo programado.
- No cambia el código ni el comportamiento: la spec `asistente` (requisitos *Consultar movimientos
  desde el asistente* y *Consultar el saldo desde el asistente*) ya describe la forma real, y
  `AssistantControllerTest` ya la fija (`amountBase` y `totalsByType` no existen). Por eso el change
  lleva `skip_specs: true`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: la spec `asistente` ya es coherente con el código (segundo criterio de FIN-64, cumplido
sin cambios).

## Fuera de alcance

- Cambiar la forma de `report` o `balance` para que se parezcan a `/reports`: el reporte liviano es
  una decisión de FA-148, y el issue pide documentarlo, no cambiarlo.
- La copia de `docs/api/` en `financeapp-fr`: se trae con `npm run sincronizar-contrato` desde el
  front, en FIN-115.

## Impact

- `docs/api/asistente.md`, solo la sección de la respuesta 200 de `POST /api/assistant/messages`.
- `docs/api/contrato-api.md` no cambia: su fila del endpoint no describe la respuesta.
- Ni código, ni tests, ni `bruno/`.
