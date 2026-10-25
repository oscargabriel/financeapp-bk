# Proposal

Origen: FIN-155, del epic FIN-9 (Finanzas compartidas). El pedido llegó el 18-10-2026 junto con el
del rojo de «Por completar» (FIN-156) y el diálogo de aprobar (FIN-157, que depende de este).

## Why

Hoy el pendiente de un gasto compartido le llega a quien debe sin cuenta ni categoría, y para
aprobarlo tiene que elegir las dos aunque tenga una categoría con el mismo nombre que la de quien
pagó, como «Mercado», que traen todos desde la semilla. El front necesita que el pendiente ya traiga
esa categoría y poder aprobarlo mandando solo la cuenta.

## What Changes

- Al compartir un gasto, el pendiente de cada persona trae `categoryId` de su categoría viva de
  gasto (`EXPENSE` o `BOTH`) cuyo nombre es igual al de la categoría de quien pagó, sin distinguir
  mayúsculas ni tildes. Si tiene varias así («Café» y «Cafe»), gana la que coincide también en las
  tildes; si ninguna coincide así, o no tiene ninguna, llega en `null`. `accountId` sigue en `null`.
- El ingreso de una transferencia compartida y el ingreso que recibe quien pagó siguen sin
  categoría.
- `POST /api/transactions/{id}/approve` sobre un pendiente sin cuenta: `accountId` sigue siendo
  obligatorio; `categoryId` pasa a ser opcional si el pendiente ya trae categoría. Sin `categoryId`
  se confirma con la que trae, y con `categoryId` la cambia. Si la que trae ya no sirve (se borró),
  responde 400 `VALIDATION_ERROR` en `categoryId`, como una categoría elegida que no existe. Un
  pendiente sin categoría sigue exigiendo `categoryId`.
- Contrato: el cuerpo de `approve` no cambia de forma. Cambia qué campo es obligatorio y que un
  pendiente con categoría ya no da el error en `categoryId` cuando falta. Se actualizan
  `docs/api/compartidos.md`, `docs/api/transacciones.md` y la fila de `approve` en
  `contrato-api.md`.
- La aprobación en lote no cambia: un compartido sigue sin cuenta y queda pendiente con su error en
  `accountId`.

Decisiones del epic que aplica:

- «Reemplaza la del 13-10-2026 sobre el pendiente sin categoría: el pendiente de un gasto
  compartido le llega a quien debe con la categoría suya que tenga el mismo nombre que la de quien
  pagó, sin distinguir mayúsculas ni tildes, y que aplique a gastos. Si no tiene una así, llega sin
  categoría. La cuenta sigue llegando vacía» (18-10-2026).
- «Al aprobar, quien debe puede cambiar la categoría que trae el pendiente; si no manda otra, se
  queda la que trae» (18-10-2026).
- «Aprobar en lote no es todo o nada […] No se aprueban los que no tienen datos completos (cuenta y
  categoría, como un compartido)» (18-10-2026): la cuenta sigue faltando, así que el lote no cambia.

## Fuera de alcance

- Poner categoría al ingreso de una transferencia compartida o al ingreso de quien pagó (fuera de
  alcance del epic, 18-10-2026).
- Elegir cuenta y categoría para varios compartidos a la vez al aprobar en lote (epic, 18-10-2026).
- Sugerir la cuenta: sigue llegando vacía.
- Recalcular la categoría de los pendientes compartidos que ya existen, o de los que siguen
  pendientes cuando quien debe crea, renombra o borra una categoría: la categoría se resuelve una
  vez, al compartir.
- Lo visual de «Por completar» y del diálogo de aprobar: FIN-156 y FIN-157, del front.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `compartidos`: el pendiente de quien debe trae la categoría equivalente, y aprobar un pendiente
  compartido ya no exige `categoryId` si la trae.
- `transacciones`: la aprobación de un pendiente sin cuenta ya no exige siempre `categoryId`.

## Impact

- Código: `CreateTransactionsUseCase` y `PartesDelAlta` (alta compartida), una clase nueva que
  decide la categoría equivalente, y `TransactionUseCase.conLaEleccion` (aprobación). Sin cambios de
  esquema, SQL ni adapters: las categorías de cada persona se leen con
  `CategoryQueryPort.findActiveByUser`, que ya existe.
- API: `GET /api/transactions/pending` y el resto de las respuestas de quien debe traen `categoryId`
  donde antes llegaba `null`; `POST /api/transactions/{id}/approve` acepta un cuerpo sin
  `categoryId` en un compartido con categoría. El front lo consume en FIN-157.
- Bruno: `bruno/shares/` cambia las aserciones que esperaban `categoryId` en `null` y agrega los
  casos nuevos.
