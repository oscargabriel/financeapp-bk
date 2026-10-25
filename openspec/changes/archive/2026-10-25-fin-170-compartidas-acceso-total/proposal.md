# Proposal

Origen: FIN-170, del epic FIN-75 (Planes de usuario). Depende de FIN-31, que dejó el plan efectivo en
`ResolvePlanPort` (en `Por revisar`).

## Why

Desde FIN-31 cada usuario tiene un plan, `FREE` o `PAID`, pero ningún endpoint lo mira: un usuario
gratis afilia, comparte y aprueba lo compartido igual que uno con acceso total. El epic decidió que
las finanzas compartidas son solo del acceso total, y el front (FIN-173) necesita el contrato del
rechazo y saber qué afiliados pueden recibir compartidos.

## What Changes

- Código de error nuevo `FULL_ACCESS_REQUIRED`. El rechazo por el plan de quien hace la petición es
  **403** con ese código; el de una persona de las partes que es gratis va dentro del 400 del lote,
  con el mismo código, sobre su `[i].shares[j].affiliationId`.
- Las ocho rutas de `/api/affiliations` (incluidas `balances` y `{id}/shares`) responden 403 a un
  usuario gratis, sin leer ni cambiar nada.
- `GET /api/affiliations` y `POST /api/affiliations/{id}/accept` traen `person.fullAccess`: `true` o
  `false` en una afiliación `ACCEPTED`, `null` en una solicitud `REQUESTED`.
- `POST /api/transactions` con `shares`: 403 si quien registra es gratis; error en la parte si la
  persona de esa afiliación es gratis. Sin `shares`, nada cambia.
- Para un usuario gratis, `GET /api/transactions/pending` deja fuera los pendientes compartidos
  (también con `sharedBy`), y aprobar o rechazar uno —de a uno, en lote o por grupo— da 403. Sus
  pendientes propios siguen igual.
- Bajar a gratis no cambia ninguna fila: todos los rechazos son lecturas, y al volver a pago todo
  está como estaba.
- Las carpetas de `bruno/` que registran usuarios para afiliar o compartir pasan a usar usuarios
  sembrados con cortesía en `test-data.sql`, porque un usuario recién registrado entra en gratis.

Decisiones del epic FIN-75 que aplica:

- Gratis no tiene finanzas compartidas: afiliados, compartir, saldos y pendientes compartidos
  (25-10-2026).
- El back calcula el plan efectivo en un solo punto (25-10-2026): todo pasa por `ResolvePlanPort`.
- El plan se consulta en cada petición, no viaja en el JWT (25-10-2026).
- Bajar a gratis no borra ni cambia nada: lo compartido queda en pausa y vuelve intacto (25-10-2026).
- Para compartir, las dos personas necesitan acceso total; las partes abiertas de un usuario gratis
  quedan pendientes (25-10-2026).
- Los usuarios nuevos entran en gratis (25-10-2026): por eso cambian las carpetas de Bruno.

## Fuera de alcance

- El bot de Telegram con un usuario gratis: FIN-171.
- La marca «Requiere acceso total» y ocultar «Compartido» en el front: FIN-172 y FIN-173.
- Integración con un proveedor de pagos y cambiar de plan desde la app (fuera de alcance del epic).
- Limitar el chat web en gratis (fuera de alcance del epic).
- Editar o borrar un movimiento propio con partes: sigue como hoy en los dos planes. Es un
  movimiento del usuario, no una acción de compartir.
- El saldo o las acciones de un usuario con acceso total frente a un afiliado que bajó a gratis:
  sigue viendo su saldo y pagando o rechazando lo que ese afiliado le compartió (ver design.md).

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `afiliaciones`: las rutas de afiliaciones exigen acceso total, y el listado dice si cada persona
  afiliada lo tiene.
- `compartidos`: compartir exige acceso total de las dos personas; los pendientes compartidos de un
  usuario gratis no se listan ni se aprueban ni se rechazan; bajar a gratis no cambia lo compartido.
- `planes`: el código y el HTTP del rechazo por plan, común a lo que se restrinja.

## Impact

- Código (`core`): `AffiliationUseCase`, `CreateTransactionsUseCase`, `TransactionBatchValidator`,
  `TransactionUseCase`, un auxiliar nuevo para exigir el acceso total, `AffiliationView` y
  `AffiliationR2dbcAdapter` (la otra persona de una aceptada), `AffiliationResponse`, `ErrorCodes`.
- Contrato: `docs/api/afiliaciones.md`, `compartidos.md`, `transacciones.md` (pendientes),
  `generalidades.md` (el código nuevo) y sus filas de `contrato-api.md`. El front lo trae con
  `npm run sincronizar-contrato`.
- Datos: `docs/database/test-data.sql` siembra los usuarios con cortesía de cinco carpetas y el
  escenario del usuario gratis con algo compartido. Sin cambio de esquema ni `update/`.
- Bruno: `affiliations/`, `shares/`, `affiliate-balances/`, `pending-batch/` y
  `pending-approve-batch/` dejan de registrar usuarios y solo pasan con `test-data.sql` recién
  cargado; carpeta nueva `shared-plan/` con los rechazos por plan.
- `AGENTS.md`: la tabla de usuarios del back, las carpetas que exigen recarga y quién consume
  `ResolvePlanPort`.
