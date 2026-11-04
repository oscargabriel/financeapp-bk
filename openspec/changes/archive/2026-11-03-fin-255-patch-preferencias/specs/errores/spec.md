# Spec Delta

## MODIFIED Requirements

### Requirement: Con Bearer válido manda el idioma guardado del usuario

Con un Bearer válido, la `description` de todos los errores de la respuesta SHALL salir en el
`language` guardado del usuario, aunque la petición traiga un `Accept-Language` distinto.

#### Scenario: 400 acumulado en inglés
- **WHEN** un usuario con `language` `en` pide `POST /api/accounts` con un cuerpo sin `name`, sin `type` y sin `currencyCode`
- **THEN** recibe 400 con un `VALIDATION_ERROR` por cada uno de `name`, `type` y `currencyCode`, y todas las `description` en inglés

#### Scenario: El idioma guardado gana a la cabecera
- **WHEN** un usuario con `language` `en` pide `POST /api/accounts` con un cuerpo sin `name` y `Accept-Language: es`
- **THEN** recibe 400 `VALIDATION_ERROR` sobre `name` con la `description` en inglés

#### Scenario: Un error de dominio en el idioma del usuario
- **WHEN** un usuario con `language` `en` pide `DELETE /api/accounts/{id}` con un id que no es suyo
- **THEN** recibe 404 `NOT_FOUND` sobre `id` con la `description` en inglés

#### Scenario: El cambio de idioma rige desde la petición siguiente
- **WHEN** un usuario cambia su `language` de `en` a `es` con `PATCH /api/users/me/preferences` y después provoca un 400 con el mismo access token
- **THEN** la `description` del 400 sale en español
