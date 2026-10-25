# planes Specification

## Purpose
El plan de cada usuario, gratis o pago, y de dónde sale: hoy, de una cortesía asignada a mano. Las
funciones que cada plan permite se describen aquí a medida que se restringen.

## Requirements

### Requirement: Plan efectivo de un usuario
El sistema SHALL resolver para cada usuario un plan efectivo, `PAID` o `FREE`. Un usuario SHALL estar
en `PAID` si tiene una cortesía vigente y en `FREE` si no. Una cortesía SHALL estar vigente si no
tiene fecha de fin o si su fecha de fin es posterior al instante de la consulta.

#### Scenario: Cortesía sin fecha de fin
- **WHEN** un usuario con una cortesía sin fecha de fin pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `PAID`

#### Scenario: Cortesía con fecha de fin futura
- **WHEN** un usuario con una cortesía que termina mañana pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `PAID`

#### Scenario: Sin cortesía
- **WHEN** un usuario sin cortesía pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `FREE`

### Requirement: Una cortesía vencida da gratis sin intervención
Una cortesía cuya fecha de fin ya pasó SHALL dar `FREE` desde el instante de su fecha de fin, sin
que ningún proceso la modifique ni la borre. La fila de la cortesía MUST NOT cambiar al vencer.

#### Scenario: Cortesía vencida ayer
- **WHEN** un usuario cuya cortesía terminó ayer pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `FREE`

#### Scenario: Cortesía que vence entre dos peticiones
- **WHEN** un usuario con una cortesía que termina a las 10:00 pide su perfil a las 09:59 y otra vez a las 10:00
- **THEN** la primera respuesta trae `plan` `PAID` y la segunda `FREE`

### Requirement: El plan se consulta en cada petición
El plan SHALL resolverse en cada petición que lo necesite, a partir de lo guardado en ese momento. El
token de acceso MUST NOT llevar el plan, y un cambio de la cortesía SHALL aplicar en la petición
siguiente, sin renovar el token.

#### Scenario: Se quita la cortesía con el token vigente
- **WHEN** a un usuario con cortesía y un token aún vigente se le borra la cortesía, y pide `GET /api/users/me` con ese mismo token
- **THEN** la respuesta es 200 con `plan` `FREE`

#### Scenario: El token no trae el plan
- **WHEN** un usuario inicia sesión
- **THEN** el access token emitido no lleva ningún claim de plan

### Requirement: Un usuario nuevo entra en gratis
Un usuario registrado por correo o con Google SHALL quedar sin cortesía, y por lo tanto en `FREE`.
Estar en la lista de admitidos MUST NOT asignar ningún plan.

#### Scenario: Alta por correo
- **WHEN** un correo admitido se registra con `POST /api/auth/register` y pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `FREE`

#### Scenario: Alta con Google
- **WHEN** un correo admitido se registra con `POST /api/auth/google/register` y pide `GET /api/users/me`
- **THEN** la respuesta trae `plan` `FREE`
