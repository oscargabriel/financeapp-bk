# Spec Delta

## ADDED Requirements

### Requirement: Rechazo por plan
Una acción que el plan del usuario no permite SHALL responder 403 con el código
`FULL_ACCESS_REQUIRED` y el campo `plan`, salvo donde el endpoint reporta sus errores por índice, que
lleva el campo de ese índice. El plan SHALL resolverse en la misma petición, y el rechazo MUST NOT
cambiar ningún dato. El formato del cuerpo y de la ruta se valida antes que el plan.

#### Scenario: Usuario gratis en una ruta restringida
- **WHEN** un usuario sin cortesía pide `GET /api/affiliations`
- **THEN** la respuesta es 403 con un error `FULL_ACCESS_REQUIRED` sobre `plan`

#### Scenario: Cortesía vencida en una ruta restringida
- **WHEN** un usuario cuya cortesía terminó ayer pide `GET /api/affiliations`
- **THEN** la respuesta es 403 con un error `FULL_ACCESS_REQUIRED` sobre `plan`

#### Scenario: Id mal formado de un usuario gratis
- **WHEN** un usuario sin cortesía pide `POST /api/affiliations/abc/accept`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` sobre `id`

### Requirement: Bajar a gratis no cambia lo compartido
Pasar de `PAID` a `FREE` MUST NOT cambiar ni borrar afiliaciones, partes ni movimientos. Al volver a
`PAID`, el usuario SHALL ver sus afiliaciones, sus saldos con cada persona y sus pendientes
compartidos tal como estaban antes de bajar.

#### Scenario: Ida y vuelta
- **WHEN** un usuario con una afiliación aceptada y un pendiente compartido pierde su cortesía, pide `GET /api/affiliations` y `GET /api/transactions/pending`, y después recibe una cortesía nueva
- **THEN** mientras es gratis recibe 403 y una lista de pendientes sin el compartido, y con la cortesía nueva la afiliación sigue `ACCEPTED` y el pendiente compartido vuelve a la lista sin cambios

#### Scenario: La otra persona no nota la pausa en sus datos
- **WHEN** un usuario con acceso total pide `GET /api/affiliations/balances` mientras su afiliado está en gratis
- **THEN** el afiliado sigue en la respuesta con las mismas partes pendientes que tenía
