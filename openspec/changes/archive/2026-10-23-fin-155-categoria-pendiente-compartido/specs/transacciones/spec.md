## MODIFIED Requirements

### Requirement: Aprobación de un pendiente
`POST /api/transactions/{id}/approve` sobre un pendiente del usuario SHALL confirmarlo y responder
200 con el movimiento completo y `"status": "CONFIRMED"`. Desde ese momento SHALL mover los saldos y
contar en los reportes. Un pendiente que ya tiene cuenta SHALL aprobarse sin cuerpo; uno sin cuenta
SHALL aprobarse con `{accountId}`, más `categoryId` si no trae categoría (ver `compartidos`).

#### Scenario: Aprobar un gasto
- **WHEN** el usuario aprueba un gasto pendiente de 45000
- **THEN** la respuesta es 200 con `"status": "CONFIRMED"`, el `currentBalance` de su cuenta baja 45000 y el gasto deja de salir en `GET /api/transactions/pending`

#### Scenario: Aprobar una transferencia
- **WHEN** el usuario aprueba una transferencia pendiente de 100000 de la cuenta A a la cuenta B
- **THEN** la respuesta es 200, el saldo de A baja 100000 y el de B sube 100000

#### Scenario: Aprobar con cuenta y categoría un pendiente sin cuenta
- **WHEN** el usuario aprueba un pendiente compartido con `{"accountId": ..., "categoryId": ...}` propios
- **THEN** la respuesta es 200 con `"status": "CONFIRMED"` y esa cuenta y esa categoría

#### Scenario: Aprobar con solo la cuenta un pendiente sin cuenta que trae categoría
- **WHEN** el usuario aprueba con `{"accountId": ...}` propio un pendiente compartido que trae categoría
- **THEN** la respuesta es 200 con `"status": "CONFIRMED"`, esa cuenta y la categoría que traía
