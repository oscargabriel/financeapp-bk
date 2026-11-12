# Spec Delta

## ADDED Requirements

### Requirement: Demasiadas peticiones responde 429 con Retry-After
Un límite de uso superado SHALL responder 429 con la forma común de los errores, el código
`TOO_MANY_REQUESTS` y la cabecera `Retry-After` con los segundos que faltan para reintentar, como
entero de 1 o más. La descripción SHALL salir en el idioma de la petición.

#### Scenario: Forma del 429
- **WHEN** una petición supera un límite de uso
- **THEN** la respuesta es 429 con `{"errors":[{code, description, field}]}`, `code` = `TOO_MANY_REQUESTS` y una cabecera `Retry-After` con un entero de 1 o más

#### Scenario: Menos de un segundo de espera
- **WHEN** falta menos de un segundo para poder reintentar
- **THEN** `Retry-After` vale 1

#### Scenario: En inglés
- **WHEN** el login responde 429 a una petición con `Accept-Language: en`
- **THEN** la descripción sale en inglés

#### Scenario: En español
- **WHEN** el login responde 429 a una petición sin `Accept-Language` o con `es`
- **THEN** la descripción sale en español
