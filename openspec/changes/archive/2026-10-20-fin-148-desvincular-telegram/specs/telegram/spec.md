## ADDED Requirements

### Requirement: El chat recibe un aviso al desvincularse
Cuando un chat que estaba vinculado se desvincula desde la cuenta —por `DELETE /api/users/me/telegram`
o por cambiar o borrar el `phone` en `PATCH /api/users/me`—, el bot SHALL enviarle, en ese chat, el
texto fijo «Este chat se desvinculó de tu cuenta de FinanceApp. Para volver a vincularlo, escríbeme y
comparte tu número.», sin botones. Un chat que no estaba vinculado MUST NOT recibir aviso.

#### Scenario: Desvinculado desde el perfil
- **WHEN** el usuario del chat privado 777001 pide `DELETE /api/users/me/telegram`
- **THEN** el bot envía al chat 777001 el aviso fijo, sin botones

#### Scenario: Mensaje después del aviso
- **WHEN** tras el aviso llega un mensaje de texto del chat 777001
- **THEN** el bot responde con el texto de chat sin vincular y el botón para compartir el contacto
- **AND** el asistente no recibe el mensaje

#### Scenario: Chat guardado con un teléfono que ya no está admitido
- **WHEN** un usuario con un chat guardado y su `phone` fuera de la lista de admitidos pide `DELETE /api/users/me/telegram`
- **THEN** el bot no envía ningún aviso

### Requirement: Un aviso fallido no deshace la desvinculación
Si Telegram no acepta el aviso o no responde dentro de su tiempo de espera, la desvinculación SHALL
quedar hecha y la respuesta del endpoint que la pidió MUST NOT cambiar. El fallo SHALL quedar en el
log sin el token del bot.

#### Scenario: La Bot API rechaza el aviso
- **WHEN** un usuario con el chat vinculado pide `DELETE /api/users/me/telegram` y la Bot API responde con error al enviar el aviso
- **THEN** la respuesta es 200 con `telegramLinked` `false`
