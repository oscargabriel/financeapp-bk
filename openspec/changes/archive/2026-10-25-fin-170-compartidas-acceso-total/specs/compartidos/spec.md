# Spec Delta

## ADDED Requirements

### Requirement: Compartir exige acceso total de quien registra
`POST /api/transactions` con algún elemento con `shares` no vacío SHALL responder 403 con code
`FULL_ACCESS_REQUIRED` y field `plan` si quien registra está en `FREE`, y no SHALL guardar ningún
elemento del lote. Un lote sin partes SHALL seguir igual en los dos planes.

#### Scenario: Gasto compartido en gratis
- **WHEN** un usuario gratis registra un gasto con una parte para una afiliación aceptada
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`, y no se crea ningún movimiento ni parte

#### Scenario: Lote mixto en gratis
- **WHEN** un usuario gratis registra un lote de dos gastos y solo el segundo trae `shares`
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`, y no entra ninguno de los dos

#### Scenario: Gasto sin partes en gratis
- **WHEN** un usuario gratis registra un gasto sin `shares`
- **THEN** la respuesta es 201 con el movimiento, como con acceso total

### Requirement: Solo se comparte con personas con acceso total
Una parte cuya afiliación aceptada es con una persona en `FREE` SHALL dar un error con code
`FULL_ACCESS_REQUIRED` sobre `[i].shares[j].affiliationId`. Va en el mismo 400 que los demás errores
del lote, y el lote no SHALL guardarse. Vale también para una transferencia compartida.

#### Scenario: Gasto con un afiliado gratis
- **WHEN** A, con cortesía, registra un gasto con partes para B, con cortesía, y C, sin cortesía, en ese orden
- **THEN** la respuesta es 400 con un solo error, code `FULL_ACCESS_REQUIRED` y field `[0].shares[1].affiliationId`, y no se crea nada

#### Scenario: Transferencia a un afiliado gratis
- **WHEN** A, con cortesía, registra una transferencia compartida para C, sin cortesía
- **THEN** la respuesta es 400 con code `FULL_ACCESS_REQUIRED` y field `[0].shares[0].affiliationId`

#### Scenario: Junto con otros errores
- **WHEN** A, con cortesía, registra un lote cuyo elemento 0 trae una parte para C, sin cortesía, y cuyo elemento 1 trae una cuenta ajena
- **THEN** la respuesta es 400 con dos errores: `FULL_ACCESS_REQUIRED` sobre `[0].shares[0].affiliationId` y `VALIDATION_ERROR` sobre `[1].accountId`

#### Scenario: Una afiliación inexistente sigue igual
- **WHEN** A, con cortesía, registra un gasto con una parte para un id de afiliación que no existe
- **THEN** la respuesta es 400 con code `VALIDATION_ERROR` sobre `[0].shares[0].affiliationId`

### Requirement: Un usuario gratis no ve sus pendientes compartidos
Para un usuario en `FREE`, `GET /api/transactions/pending` SHALL dejar fuera los pendientes que otra
persona le compartió; con `sharedBy`, SHALL responder `[]`. Sus pendientes propios SHALL salir igual
que con acceso total. Los compartidos no se borran.

#### Scenario: Pendientes de un usuario gratis
- **WHEN** un usuario gratis con un pendiente propio y uno que le compartió su afiliado pide `GET /api/transactions/pending`
- **THEN** la respuesta es 200 con el pendiente propio y sin el compartido

#### Scenario: Filtrar por quien compartió en gratis
- **WHEN** ese usuario gratis pide `GET /api/transactions/pending?sharedBy=<correo del afiliado>`
- **THEN** la respuesta es 200 con `[]`

### Requirement: Un usuario gratis no aprueba ni rechaza lo compartido
Para un usuario en `FREE`, aprobar o rechazar un pendiente compartido SHALL dar 403 con code
`FULL_ACCESS_REQUIRED`, de a uno, por grupo o en lote, sin cambiar nada. El 404 y el 409 de un id
que no es suyo o que no está pendiente SHALL ir antes. Sus pendientes propios SHALL aprobarse y
rechazarse como siempre.

#### Scenario: Aprobar uno compartido
- **WHEN** un usuario gratis pide `POST /api/transactions/{id}/approve` con cuenta sobre un pendiente que le compartieron
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`, y la parte sigue `PENDING`

#### Scenario: Rechazar uno compartido
- **WHEN** un usuario gratis pide `POST /api/transactions/{id}/reject` sobre un pendiente que le compartieron
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`, y el pendiente y la parte siguen igual

#### Scenario: Confirmar o descartar el grupo de uno compartido
- **WHEN** un usuario gratis confirma o descarta el grupo de un pendiente que le compartieron
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`

#### Scenario: Rechazo en lote con uno compartido
- **WHEN** un usuario gratis pide `POST /api/transactions/pending/reject` con un pendiente propio y, en `ids[1]`, uno que le compartieron
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `ids[1]`, y no se rechaza ninguno

#### Scenario: Rechazo en lote con un id ajeno y uno compartido
- **WHEN** un usuario gratis pide `POST /api/transactions/pending/reject` con un id que no es suyo y uno que le compartieron
- **THEN** la respuesta es 404 con code `NOT_FOUND` sobre el índice del id ajeno

#### Scenario: Aprobación en lote con uno compartido
- **WHEN** un usuario gratis pide `POST /api/transactions/pending/approve` con un pendiente propio y uno que le compartieron
- **THEN** la respuesta es 200 con el propio en `approved` y el compartido en `failed` con code `FULL_ACCESS_REQUIRED` y field `plan`

#### Scenario: Un pendiente compartido inexistente
- **WHEN** un usuario gratis pide `POST /api/transactions/{id}/reject` con un id que no existe
- **THEN** la respuesta es 404 con code `NOT_FOUND` y field `id`

#### Scenario: Aprobar uno propio en gratis
- **WHEN** un usuario gratis aprueba un pendiente propio
- **THEN** la respuesta es 200 con el movimiento `CONFIRMED`
