# Spec Delta

## MODIFIED Requirements

### Requirement: Pendientes de una cuenta borrada
Un borrado 204 SHALL eliminar, en la misma transacción, los movimientos `PENDING` del usuario cuya cuenta origen o destino sea la borrada. Antes de eliminarlos SHALL anular (`VOIDED`) sus partes compartidas `PENDING` y eliminar los pendientes asociados de los deudores, sin tocar partes resueltas. Ningún `currentBalance` SHALL cambiar, los pendientes de otras cuentas MUST NOT tocarse y un borrado distinto de 204 MUST NOT modificar nada.

#### Scenario: El borrado se lleva los pendientes de la cuenta
- **WHEN** `Caja chica`, con saldo 0, tiene un gasto pendiente y es destino de una transferencia pendiente desde `Bolsillo`, y el usuario la borra
- **THEN** la respuesta es 204 y ninguno de los dos sale en `GET /api/transactions/pending`

#### Scenario: El borrado anula las partes pendientes y quita los pendientes de los deudores
- **WHEN** el usuario tiene una cuenta con saldo 0 y un gasto `PENDING` compartido con un afiliado, y borra la cuenta con `DELETE /api/accounts/{id}`
- **THEN** la respuesta es 204, el deudor deja de ver el movimiento en `GET /api/transactions/pending` y la parte aparece con `status` `VOIDED` y `resolvedAt` informado en `GET /api/affiliations/{id}/shares`

#### Scenario: Los pendientes de otra cuenta se quedan
- **WHEN** el usuario tiene además un gasto pendiente en `Bolsillo` y borra `Caja chica`
- **THEN** el gasto pendiente de `Bolsillo` sigue en `GET /api/transactions/pending`

#### Scenario: Los saldos no cambian
- **WHEN** después del borrado el usuario pide `GET /api/accounts`
- **THEN** `Bolsillo` tiene el mismo `currentBalance` que antes de crear la transferencia pendiente

#### Scenario: Un borrado rechazado no elimina pendientes
- **WHEN** `Caja chica` tiene saldo -30000 y pendientes, y el usuario la borra
- **THEN** la respuesta es 409 con un error `RESOURCE_IN_USE` en `currentBalance`, y sus pendientes siguen en `GET /api/transactions/pending`
