# planes Specification

## Purpose
El plan de cada usuario, `FREE`, `COURTESY` o `PAID`, guardado en el usuario con una fecha de fin
opcional.
Las funciones que cada plan permite se describen aquí a medida que se restringen.

## Requirements

### Requirement: Plan efectivo de un usuario
El sistema SHALL resolver para cada usuario un plan efectivo, `FREE`, `COURTESY` o `PAID`, a partir
de su plan guardado y su fecha de fin. Si el guardado es `FREE`, el efectivo SHALL ser `FREE`. Si
no, SHALL ser el guardado mientras no tenga fecha de fin o su fecha de fin sea posterior al instante
de la consulta. `COURTESY` y `PAID` SHALL dar acceso total; `FREE` MUST NOT darlo.

#### Scenario: Cortesía sin fecha de fin
- **WHEN** un usuario con el plan `COURTESY` sin fecha de fin pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `COURTESY`

#### Scenario: Cortesía con fecha de fin futura
- **WHEN** un usuario con el plan `COURTESY` que termina mañana pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `COURTESY`

#### Scenario: Pago vigente
- **WHEN** un usuario con el plan `PAID` que termina mañana pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `PAID`

#### Scenario: Sin cortesía
- **WHEN** un usuario con el plan `FREE` pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `FREE`

### Requirement: Una cortesía vencida da gratis sin intervención
Un plan `COURTESY` o `PAID` cuya fecha de fin ya pasó SHALL dar `FREE` desde el instante de su fecha
de fin, que es exclusivo, sin que ningún proceso lo modifique. El plan guardado y su fecha de fin MUST
NOT cambiar al vencer: una cortesía vencida sigue guardada como `COURTESY`.

#### Scenario: Cortesía vencida ayer
- **WHEN** un usuario con el plan `COURTESY` que terminó ayer pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `FREE`
- **AND** su plan guardado sigue siendo `COURTESY` con la misma fecha de fin

#### Scenario: Cortesía que vence entre dos peticiones
- **WHEN** un usuario con el plan `COURTESY` que termina a las 10:00 pide su perfil a las 09:59 y otra vez a las 10:00
- **THEN** la primera respuesta trae `plan` `COURTESY` y la segunda `FREE`

### Requirement: El plan se consulta en cada petición
El plan SHALL resolverse en cada petición que lo necesite, a partir de lo guardado en ese momento. El
token de acceso MUST NOT llevar el plan, y un cambio del plan guardado o de su fecha de fin SHALL
aplicar en la petición siguiente, sin renovar el token.

#### Scenario: Se quita la cortesía con el token vigente
- **WHEN** a un usuario `COURTESY` con un token aún vigente se le baja el plan guardado a `FREE`, y pide `GET /api/users/me` con ese mismo token
- **THEN** la respuesta es 200 con `plan` `FREE`

#### Scenario: El token no trae el plan
- **WHEN** un usuario inicia sesión
- **THEN** el access token emitido no lleva ningún claim de plan

### Requirement: Un usuario nuevo entra en gratis
Un usuario registrado por correo o con Google SHALL quedar con el plan `FREE`, sin fecha de fin.
Estar en la lista de admitidos MUST NOT asignar ningún plan.

#### Scenario: Alta por correo
- **WHEN** un correo admitido se registra con `POST /api/auth/register` y pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `FREE`

#### Scenario: Alta con Google
- **WHEN** un correo admitido se registra con `POST /api/auth/google/register` y pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `FREE`

### Requirement: Rechazo por plan
Una acción que el plan del usuario no permite SHALL responder 403 con el código
`FULL_ACCESS_REQUIRED` y el campo `plan`, salvo donde el endpoint reporta sus errores por índice, que
lleva el campo de ese índice. El plan SHALL resolverse en la misma petición, y el rechazo MUST NOT
cambiar ningún dato. El formato del cuerpo y de la ruta se valida antes que el plan.

#### Scenario: Usuario gratis en una ruta restringida
- **WHEN** un usuario con el plan `FREE` pide `GET /api/affiliations`
- **THEN** la respuesta es 403 con un error `FULL_ACCESS_REQUIRED` sobre `plan`

#### Scenario: Cortesía vencida en una ruta restringida
- **WHEN** un usuario con el plan `COURTESY` que terminó ayer pide `GET /api/affiliations`
- **THEN** la respuesta es 403 con un error `FULL_ACCESS_REQUIRED` sobre `plan`

#### Scenario: Cortesía vigente en una ruta restringida
- **WHEN** un usuario con el plan `COURTESY` sin fecha de fin pide `GET /api/affiliations`
- **THEN** la respuesta es 200 con sus afiliaciones

#### Scenario: Id mal formado de un usuario gratis
- **WHEN** un usuario con el plan `FREE` pide `POST /api/affiliations/abc/accept`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` sobre `id`

### Requirement: Bajar a gratis no cambia lo compartido
Pasar de acceso total (`COURTESY` o `PAID`) a `FREE` MUST NOT cambiar ni borrar afiliaciones, partes
ni movimientos. Al volver a tener acceso total, el usuario SHALL ver sus afiliaciones, sus saldos con
cada persona y sus pendientes compartidos tal como estaban antes de bajar.

#### Scenario: Ida y vuelta
- **WHEN** un usuario `COURTESY` con una afiliación aceptada y un pendiente compartido baja a `FREE`, pide `GET /api/affiliations` y `GET /api/transactions/pending`, y después vuelve a `COURTESY`
- **THEN** mientras es gratis recibe 403 y una lista de pendientes sin el compartido, y de vuelta en `COURTESY` la afiliación sigue `ACCEPTED` y el pendiente compartido vuelve a la lista sin cambios

#### Scenario: La otra persona no nota la pausa en sus datos
- **WHEN** un usuario con acceso total pide `GET /api/affiliations/balances` mientras su afiliado está en gratis
- **THEN** el afiliado sigue en la respuesta con las mismas partes pendientes que tenía

### Requirement: Un usuario tiene un solo plan guardado
Cada usuario SHALL tener exactamente un plan guardado con una fecha de fin opcional, sin historial.
Asignar `PAID` a un usuario `COURTESY` SHALL reemplazar la cortesía y su fecha de fin; si el pago
vence, el usuario SHALL quedar en `FREE`, no en la cortesía anterior. Un plan `FREE` MUST NOT tener
fecha de fin: la base SHALL rechazar esa escritura.

#### Scenario: El pago que vence no devuelve la cortesía
- **WHEN** a un usuario `COURTESY` sin fecha de fin se le asigna `PAID` con una fecha de fin, y esa fecha pasa
- **THEN** su perfil trae `plan` `FREE`

#### Scenario: Gratis con fecha de fin
- **WHEN** se intenta guardar el plan `FREE` con una fecha de fin
- **THEN** la base rechaza la escritura por la restricción `ck_users_plan_fin` y el usuario no cambia

#### Scenario: Valor de plan desconocido
- **WHEN** se intenta guardar un plan que no es `FREE`, `COURTESY` ni `PAID`
- **THEN** la base rechaza la escritura por la restricción `ck_users_plan` y el usuario no cambia
