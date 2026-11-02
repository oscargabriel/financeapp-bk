# Spec Delta

## ADDED Requirements

### Requirement: Parches simultáneos del perfil
Dos `PATCH /api/users/me` del mismo usuario que se solapan SHALL guardar los cambios de los dos si tocan
campos distintos: un parche MUST NOT escribir un campo que no cambia respecto del perfil que leyó. Las
validaciones, su orden y los efectos de cambiar el idioma o el celular SHALL ser los de un parche solo.
Sobre un mismo campo SHALL quedar el valor del último que se guarde.

#### Scenario: Los dos formatos a la vez
- **WHEN** se solapan un parche con `{"dateFormat": "iso"}` y otro con `{"numberFormat": "comma-dot"}`
- **THEN** los dos responden 200, y `GET /api/users/me` trae `dateFormat` `iso` y `numberFormat` `comma-dot`

#### Scenario: Borrar un opcional mientras otro parche cambia otro campo
- **WHEN** se solapan un parche con `{"lastName": "", "phone": ""}` y otro con `{"timezone": "Europe/Madrid"}`
- **THEN** los dos responden 200, y `GET /api/users/me` trae `lastName` y `phone` en `null` y `timezone` `Europe/Madrid`

#### Scenario: Cambiar el celular mientras otro parche cambia otro campo
- **WHEN** un usuario con `telegramLinked` `true` solapa un parche que cambia su `phone` con otro que solo trae `firstName`
- **THEN** los dos responden 200, y `GET /api/users/me` trae los dos valores y `telegramLinked` `false`
- **AND** el bot envía un solo aviso de desvinculación

#### Scenario: Cambiar el idioma mientras otro parche cambia otro campo
- **WHEN** un usuario con idioma `es` solapa un parche con `{"language": "en"}` y otro con `{"firstName": "Otro"}`
- **THEN** los dos responden 200, y `GET /api/users/me` trae `language` `en` y `firstName` `Otro`
- **AND** en `GET /api/categories` su `Otros gastos` se llama `Other expenses`

#### Scenario: Repetir el valor que se leyó no revierte a otro parche
- **WHEN** se solapan un parche que cambia el `phone` a otro valor y uno que manda el `phone` que el usuario tenía antes
- **THEN** los dos responden 200, y `GET /api/users/me` trae el `phone` nuevo

#### Scenario: Dos valores para el mismo campo
- **WHEN** se solapan dos parches con `dateFormat` distintos, los dos diferentes del guardado
- **THEN** los dos responden 200, y `GET /api/users/me` trae el `dateFormat` del último que se guardó

#### Scenario: Un parche rechazado no pisa al otro
- **WHEN** se solapan un parche con `{"dateFormat": "iso"}` y otro con `{"numberFormat": "comma-dot", "phone": "<el celular de otro usuario>"}`
- **THEN** el primero responde 200, el segundo 409 con un error `DUPLICATE_RESOURCE` en el campo `phone`
- **AND** `GET /api/users/me` trae `dateFormat` `iso` y el `numberFormat` y el `phone` de antes
