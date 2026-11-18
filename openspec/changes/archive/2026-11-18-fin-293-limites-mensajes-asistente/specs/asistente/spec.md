# Spec Delta

## ADDED Requirements

### Requirement: Cupo de mensajes por usuario

El asistente SHALL contar los mensajes válidos admitidos por usuario en la instancia, sumando web y Telegram. Los topes son configurables y valen por defecto 10 en el último minuto y 200 en las últimas 24 horas. Un mensaje solo entra si hay cupo en ambas ventanas.

#### Scenario: El décimo entra y el undécimo espera

- **WHEN** un usuario lleva nueve mensajes admitidos en el último minuto entre ambos canales y manda dos mensajes válidos, con cupo diario
- **THEN** se procesa exactamente uno, incluso si llegan a la vez
- **AND** el rechazo no consume cupo, no cambia los pendientes ni la conversación y no llama al modelo

#### Scenario: El minuto está libre pero se agotó el día

- **WHEN** el usuario envía el mensaje 201 con 200 admitidos en las últimas 24 horas y ninguno en el último minuto
- **THEN** se rechaza el mensaje hasta que el más antiguo salga de la ventana de 24 horas
- **AND** otro usuario con cupo puede enviar su mensaje

#### Scenario: Reintento en el límite exacto

- **WHEN** un mensaje admitido cumple exactamente un minuto o 24 horas
- **THEN** deja de ocupar cupo en la ventana correspondiente y se admite el siguiente mensaje si ambas tienen espacio

### Requirement: Respuesta web al agotar el cupo

`POST /api/assistant/messages` SHALL responder 429 a un mensaje válido JSON o multipart que exceda el cupo. El error lleva `code=TOO_MANY_REQUESTS`, `field=data`, la descripción en el idioma de la petición y `Retry-After` en segundos enteros redondeados hacia arriba hasta que ambas ventanas tengan cupo.

#### Scenario: JSON o multipart con ambas ventanas agotadas

- **WHEN** el usuario envía un mensaje válido en cualquiera de los dos formatos y faltan 2 segundos para liberar el minuto y 12,3 segundos para liberar el día
- **THEN** recibe 429 con `Retry-After: 13`, el código y el campo indicados, y la descripción en español o inglés según la petición

#### Scenario: Una entrada inválida conserva su error y su cupo

- **WHEN** llega un JSON con texto en blanco, un multipart con archivo inválido o parte desconocida, o un cuerpo JSON que supera el máximo de lectura
- **THEN** se conserva, respectivamente, 400 `VALIDATION_ERROR` en `data`, `file` o el nombre de la parte, o 413 `PAYLOAD_TOO_LARGE` en `body`
- **AND** ninguno cuenta, incluso si el usuario ha alcanzado su límite

#### Scenario: Autenticación y consulta de límites

- **WHEN** se envía un mensaje sin JWT o con la credencial Basic
- **THEN** se recibe 401 `UNAUTHENTICATED` en `authorization` antes de acceder al cupo
- **AND** un usuario autenticado con el cupo agotado puede consultar `GET /api/assistant/limits` y obtiene los límites de contenido habituales
