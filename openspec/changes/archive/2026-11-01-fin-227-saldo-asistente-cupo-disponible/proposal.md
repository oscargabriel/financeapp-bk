# Proposal

Origen: FIN-227, del epic FIN-11 (Asistente y Telegram). Lo sigue FIN-228, que muestra el mismo dato en
el chat web.

## Why

La consulta de saldo del asistente solo lee nombre, moneda y saldo de cada cuenta, así que el bot de
Telegram presenta la deuda de una tarjeta como si fuera su saldo (`Visa: -658.000 COP`) en vez de decir
cuánto cupo queda.

## What Changes

- `POST /api/assistant/messages`, intent `GET_BALANCE`: cada elemento de `balance.accounts` agrega
  `availableCredit` (number, nullable), con el mismo valor de `GET /api/reports/balance`, que descuenta
  las cuotas que todavía no llegan. Es `null` en cuentas que no son `CREDIT` y en tarjetas sin cupo
  cargado.
- `currentBalance` no cambia y no hay errores nuevos. Los escenarios de 401 del endpoint siguen como
  están.
- El bot de Telegram muestra una tarjeta con cupo como `Visa: 4.342.000 COP disponible`, y en inglés
  `Visa: 4,342,000 COP available`. Una tarjeta sin cupo y las demás cuentas siguen como
  `Billetera: 120.000 COP`.
- El contrato (`docs/api/asistente.md`, `docs/api/telegram.md`, la fila de `contrato-api.md`) y la
  colección `bruno/assistant/` se actualizan.
- Incluye FIN-231, por decisión del usuario: el gasto de `bruno/reports/otro-usuario-gasto.yml` pasa a
  las 00:00 del día 1, porque a las 12:00 la colección fallaba el día 1 antes del mediodía. No cambia
  comportamiento de la app.

Se aplica el `## Contrato` de FIN-227 sin cambios. El contrato descarta cambiar el significado de
`currentBalance` en esta respuesta, porque dejaría de coincidir con `GET /api/reports/balance`.

Decisión del epic que aplica: «Al consultar el saldo en el bot y en el chat web, una tarjeta con cupo
muestra el cupo disponible con la palabra "disponible". Una sin cupo cargado sigue mostrando su saldo.
Reemplaza lo que decía el contrato del asistente: `availableCredit` no venía en `balance.accounts`»
(01-11-2026). También sigue vigente «Se puede consultar el saldo total y el de cada cuenta»
(13-10-2026).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: el `balance` de `GET_BALANCE` trae `availableCredit` en cada cuenta.
- `telegram`: la línea de una tarjeta con cupo muestra el cupo disponible, en español y en inglés.

## Fuera de alcance

- El chat web: es FIN-228, en `financeapp-fr`.
- La pantalla de Inicio del front que motivó el pedido (FIN-2).
- Video, álbumes de fotos en Telegram y guardar el historial del chat web, que el epic deja fuera.
- El texto de `message` del asistente, que no nombra cuentas.
- `currentBalance`, `GET /api/reports/balance` y la fórmula del cupo en el core.

## Impact

- `ia`: `AssistantBalance.AccountBalance`, `AsistenteSaldoR2dbcAdapter`, `AssistantMessageResponse`.
- `telegram`: `RespuestaDelAsistente.Cuenta`, `TextosDelBot`, `messages.properties`,
  `messages_en.properties`.
- `puente`: `AsistenteDelBotAdapter`.
- API: un campo nuevo en la respuesta, aditivo. Solo cambia para quien compare las claves de la cuenta
  de forma exacta. FIN-228 lo consume.
- Sin cambios de esquema ni de datos: `finance.committed_credit` ya existe.
- `AGENTS.md`: el cupo pasa a la lista de reglas del core que `ia` copia.
