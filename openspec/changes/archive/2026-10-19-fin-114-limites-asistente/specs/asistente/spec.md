## ADDED Requirements

### Requirement: Límites publicados del mensaje
`GET /api/assistant/limits` SHALL responder 200 con los límites que aplica `POST
/api/assistant/messages` en multipart: `maxImages` (N), `maxAudios`, `maxFileBytes`,
`maxTotalBytes`, `maxTextLength`, `imageTypes` y `audioTypes`, los dos últimos con los
`Content-Type` admitidos. Cada valor SHALL ser el mismo con el que la validación rechaza un mensaje:
cambiar N en el servicio SHALL cambiar a la vez lo publicado y lo rechazado. El endpoint SHALL NOT
llamar al modelo.

#### Scenario: Límites por defecto
- **WHEN** el servicio arranca sin `ASISTENTE_MAX_IMAGENES` y se piden los límites con el JWT de un usuario
- **THEN** la respuesta es 200 con `maxImages` 3, `maxAudios` 1, `maxFileBytes` 5242880, `maxTotalBytes` 10485760 y `maxTextLength` 1000

#### Scenario: Tipos admitidos
- **WHEN** se piden los límites con el JWT de un usuario
- **THEN** `imageTypes` es `image/jpeg`, `image/png`, `image/webp`, `image/heic` e `image/heif`, y `audioTypes` es `audio/ogg`, `audio/mpeg`, `audio/wav`, `audio/aac`, `audio/flac`, `audio/webm` y `audio/mp4`, en ese orden

#### Scenario: Con la variable
- **WHEN** el servicio arranca con `ASISTENTE_MAX_IMAGENES=5` y se piden los límites
- **THEN** `maxImages` es 5, y un mensaje con 6 imágenes recibe 400 con un error `VALIDATION_ERROR` en el campo `file`

#### Scenario: Un mensaje en los límites publicados
- **WHEN** un mensaje multipart lleva `maxImages` imágenes y `maxAudios` audios de los tipos publicados, ninguno por encima de `maxFileBytes` y entre todos no más de `maxTotalBytes`
- **THEN** el mensaje llega al modelo

#### Scenario: Un audio más de los publicados
- **WHEN** un mensaje multipart lleva `maxAudios` más un audio
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `file` y el modelo no se llama

### Requirement: Límites autenticados con JWT
`GET /api/assistant/limits` SHALL exigir el JWT de la API. Sin token, o con la credencial Basic
compartida de `/auth/*` y `/status`, SHALL responder 401.

#### Scenario: Límites sin token
- **WHEN** se piden los límites sin `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y `WWW-Authenticate: Bearer`

#### Scenario: Límites con la credencial Basic
- **WHEN** se piden los límites con la credencial Basic compartida
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`
