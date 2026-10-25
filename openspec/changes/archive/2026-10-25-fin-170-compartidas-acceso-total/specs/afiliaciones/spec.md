# Spec Delta

## ADDED Requirements

### Requirement: Las afiliaciones exigen acceso total
Las ocho rutas de `/api/affiliations` —listar, enviar, aceptar, rechazar, cancelar, desvincular,
`balances` y `{id}/shares`— SHALL responder 403 con code `FULL_ACCESS_REQUIRED` y field `plan` a un
usuario en `FREE`, sin leer la relación ni cambiar nada. El 403 SHALL ir antes del 404 y del 409 de
la relación; el formato del id y del cuerpo se validan antes.

#### Scenario: Listar en gratis
- **WHEN** un usuario gratis con una afiliación aceptada pide `GET /api/affiliations`
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`

#### Scenario: Enviar en gratis
- **WHEN** un usuario gratis envía `POST /api/affiliations` con un correo válido
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`, y no se crea ninguna solicitud

#### Scenario: Enviar en gratis con un correo inválido
- **WHEN** un usuario gratis envía `POST /api/affiliations` con `"email": "no-es-correo"`
- **THEN** la respuesta es 400 con code `VALIDATION_ERROR` y field `email`

#### Scenario: Aceptar en gratis
- **WHEN** un usuario gratis acepta una solicitud que recibió
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`, y la solicitud sigue `REQUESTED`

#### Scenario: Desvincular en gratis
- **WHEN** un usuario gratis desvincula una afiliación aceptada
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`, y la afiliación sigue `ACCEPTED`

#### Scenario: Una relación ajena en gratis
- **WHEN** un usuario gratis pide `POST /api/affiliations/{id}/cancel` con el id de una relación de otros
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`

#### Scenario: Saldos en gratis
- **WHEN** un usuario gratis con partes pendientes pide `GET /api/affiliations/balances`
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`

#### Scenario: Detalle de partes en gratis
- **WHEN** un usuario gratis pide `GET /api/affiliations/{id}/shares` de una afiliación aceptada
- **THEN** la respuesta es 403 con code `FULL_ACCESS_REQUIRED` y field `plan`

#### Scenario: Sin credencial
- **WHEN** se pide `GET /api/affiliations` sin `Authorization`
- **THEN** la respuesta es 401 con code `UNAUTHENTICATED`, antes de mirar ningún plan

### Requirement: Acceso total de cada persona afiliada
En una relación `ACCEPTED`, `person.fullAccess` SHALL ser `true` si la otra persona está en `PAID` y
`false` si está en `FREE`, resuelto en esa petición. En una relación `REQUESTED`, enviada o recibida,
SHALL ser `null`: no se comparte con una solicitud sin aceptar, y en una enviada diría si el correo
tiene cuenta.

#### Scenario: Afiliado con acceso total
- **WHEN** A y B están afiliados, los dos con cortesía, y A lista sus afiliaciones
- **THEN** la de B sale con `"fullAccess": true` en `person`

#### Scenario: Afiliado gratis
- **WHEN** A, con cortesía, está afiliado con B, sin cortesía, y A lista sus afiliaciones
- **THEN** la de B sale con `"fullAccess": false` en `person`

#### Scenario: Solicitud enviada sin aceptar
- **WHEN** A envía una solicitud a un correo con cuenta y con cortesía
- **THEN** la respuesta 201 y el listado de A traen `"fullAccess": null` en `person`

#### Scenario: Solicitud recibida sin aceptar
- **WHEN** B, con cortesía, envió una solicitud a A y A lista sus afiliaciones
- **THEN** la de B sale con `"fullAccess": null` en `person`

#### Scenario: Al aceptar
- **WHEN** B, con cortesía, acepta la solicitud que le envió A, también con cortesía
- **THEN** la respuesta 200 trae `"fullAccess": true` en `person`

## MODIFIED Requirements

### Requirement: Listar las relaciones del usuario
`GET /api/affiliations` SHALL responder 200 con las relaciones abiertas (`REQUESTED` o `ACCEPTED`) en
las que participa el usuario, como remitente o como destinatario, de la más reciente a la más
antigua por `createdAt`. Cada una SHALL traer `id`, `status`, `direction` (`SENT` o `RECEIVED`),
`person` (`email`, `firstName`, `lastName`, `fullAccess`), `createdAt` y `updatedAt`. Las rechazadas,
canceladas y desvinculadas no SHALL salir. Sin relaciones, `[]`.

#### Scenario: Recibida
- **WHEN** B envió una solicitud a A y A lista sus afiliaciones
- **THEN** sale con `"direction": "RECEIVED"`, `"status": "REQUESTED"` y en `person` el correo, el nombre y el apellido de B

#### Scenario: Aceptada
- **WHEN** A envió una solicitud a B, B la aceptó y A lista sus afiliaciones
- **THEN** sale con `"direction": "SENT"`, `"status": "ACCEPTED"` y en `person` el correo, el nombre y el apellido de B

#### Scenario: Cerradas fuera del listado
- **WHEN** las solicitudes de A fueron rechazadas, canceladas o desvinculadas
- **THEN** ninguna de ellas sale en el listado de A ni en el de la otra persona

#### Scenario: Relaciones de otros
- **WHEN** B y C tienen una afiliación y A lista las suyas
- **THEN** esa afiliación no sale en el listado de A
