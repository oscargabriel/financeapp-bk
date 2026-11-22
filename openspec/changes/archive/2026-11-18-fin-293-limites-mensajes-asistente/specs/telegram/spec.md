# Spec Delta

## ADDED Requirements

### Requirement: Aviso al agotar el cupo del asistente

El bot SHALL aplicar al mensaje de un chat vinculado el cupo del usuario que comparte con la web. Si se agota, el bot informa en el idioma del perfil que se alcanzó el límite y cuántos segundos faltan para reintentar. El webhook responde 200.

#### Scenario: Queda cupo tras usar el chat web

- **WHEN** un usuario habilitado manda un mensaje válido al bot con un cupo restante en ambas ventanas
- **THEN** el webhook devuelve 200, se procesa el mensaje y la siguiente petición web del mismo usuario encuentra el cupo consumido

#### Scenario: El usuario vinculado ya consumió su cupo

- **WHEN** llega un mensaje válido del usuario con cualquiera de las dos ventanas llena
- **THEN** el webhook responde 200 y el bot envía al chat la espera en segundos en español o inglés según el perfil
- **AND** no se llama al modelo ni se generan pendientes

#### Scenario: Un update inválido conserva el error del webhook

- **WHEN** el webhook recibe un cuerpo malformado o un update sin `update_id`
- **THEN** responde 400 con `JSON_PARSING_ERROR` en `body` o `VALIDATION_ERROR` en `updateId`, respectivamente, sin consumir cupo

#### Scenario: El webhook requiere su secreto

- **WHEN** el update llega sin el secreto correcto, incluso si lleva Basic o Bearer
- **THEN** se recibe 401 `UNAUTHENTICATED` en `authorization` y el usuario conserva su cupo
