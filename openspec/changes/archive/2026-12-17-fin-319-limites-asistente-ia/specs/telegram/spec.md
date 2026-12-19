# Spec Delta — telegram

## ADDED Requirements

### Requirement: Texto o pie demasiado largo en Telegram
Si un mensaje de texto o el pie de una foto, nota de voz o audio enviado desde un chat privado vinculado supera los 1000 caracteres, el bot SHALL responder que el mensaje es demasiado largo en el idioma del usuario (`es` o `en`), sin truncar el texto, sin descargar el archivo adjunto, sin consumir cupo y sin llamar al asistente.

#### Scenario: Texto de más de 1000 caracteres en español
- **WHEN** un chat privado vinculado a un usuario con idioma `es` envía un mensaje de texto de 1001 caracteres
- **THEN** el webhook responde 200
- **AND** el bot envía `El mensaje es demasiado largo. Escribe hasta 1000 caracteres.`
- **AND** no llama al asistente ni consume cupo

#### Scenario: Pie de foto de más de 1000 caracteres en inglés
- **WHEN** un chat privado vinculado a un usuario con idioma `en` envía una foto con un `caption` de 1001 caracteres
- **THEN** el webhook responde 200
- **AND** el bot envía `The message is too long. Write up to 1000 characters.`
- **AND** no descarga la foto ni llama al asistente

#### Scenario: Texto de exactamente 1000 caracteres
- **WHEN** un chat privado vinculado envía un mensaje de texto de exactamente 1000 caracteres
- **THEN** el bot entrega el texto completo al asistente sin truncarlo
