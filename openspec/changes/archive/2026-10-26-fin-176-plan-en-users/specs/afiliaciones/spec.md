# Spec Delta

## MODIFIED Requirements

### Requirement: Acceso total de cada persona afiliada
En una relación `ACCEPTED`, `person.fullAccess` SHALL ser `true` si la otra persona tiene acceso
total (`COURTESY` o `PAID`) y `false` si está en `FREE`, resuelto en esa petición. En una relación
`REQUESTED`, enviada o recibida, SHALL ser `null`: no se comparte con una solicitud sin aceptar, y en
una enviada diría si el correo tiene cuenta.

#### Scenario: Afiliado con acceso total
- **WHEN** A y B están afiliados, los dos en `COURTESY`, y A lista sus afiliaciones
- **THEN** la de B sale con `"fullAccess": true` en `person`

#### Scenario: Afiliado gratis
- **WHEN** A, en `COURTESY`, está afiliado con B, en `FREE`, y A lista sus afiliaciones
- **THEN** la de B sale con `"fullAccess": false` en `person`

#### Scenario: Solicitud enviada sin aceptar
- **WHEN** A envía una solicitud a un correo con cuenta y en `COURTESY`
- **THEN** la respuesta 201 y el listado de A traen `"fullAccess": null` en `person`

#### Scenario: Solicitud recibida sin aceptar
- **WHEN** B, en `COURTESY`, envió una solicitud a A y A lista sus afiliaciones
- **THEN** la de B sale con `"fullAccess": null` en `person`

#### Scenario: Al aceptar
- **WHEN** B, en `COURTESY`, acepta la solicitud que le envió A, también en `COURTESY`
- **THEN** la respuesta 200 trae `"fullAccess": true` en `person`
