## ADDED Requirements

### Requirement: El comando /desvincular pide confirmación
El texto `/desvincular`, con o sin algo después de un espacio, en un chat privado vinculado SHALL
recibir «¿Quieres desvincular este chat de tu cuenta de FinanceApp? Para volver a vincularlo tendrás
que compartir tu número otra vez.» con dos botones inline, «Desvincular» y «Cancelar». Ese mensaje
MUST NOT llegar al asistente ni cambiar la vinculación.

#### Scenario: Comando en un chat vinculado
- **WHEN** llega el texto `/desvincular` del chat 777001, vinculado a Ana
- **THEN** responde 200
- **AND** el bot envía el texto de confirmación con los botones Desvincular y Cancelar
- **AND** el asistente no recibe el mensaje y el chat sigue vinculado a Ana

#### Scenario: Comando en un chat sin vincular
- **WHEN** llega el texto `/desvincular` del chat privado 123456, sin vincular
- **THEN** responde 200
- **AND** el bot envía el texto fijo de chat sin vincular con el botón para compartir el contacto

### Requirement: Desvincular el chat desde el bot
Al tocar «Desvincular» en un chat privado vinculado, el bot SHALL quitar el chat a su usuario sin
tocar su `phone` ni la lista de admitidos, quitar los botones del mensaje y enviar el aviso de
desvinculación. Si quitar el chat falla, SHALL responder «No pude procesar tu mensaje. Intenta de
nuevo en un momento.», dejar los botones y no enviar el aviso.

#### Scenario: Desvincular tras el comando
- **WHEN** Ana toca Desvincular en el mensaje de confirmación del chat 777001
- **THEN** responde 200
- **AND** `GET /api/users/me` de Ana devuelve `telegramLinked` `false` y el mismo `phone`
- **AND** el bot quita los botones y envía al chat 777001 el aviso fijo de desvinculación

#### Scenario: Volver a vincular tras desvincular desde el bot
- **WHEN** tras desvincular desde el bot, Ana comparte su contacto propio desde el mismo chat
- **THEN** el chat vuelve a quedar vinculado a Ana

#### Scenario: La base falla al desvincular
- **WHEN** Ana toca Desvincular y no se puede quitar el chat
- **THEN** el bot envía el texto de reintentar, los botones quedan y no envía el aviso

### Requirement: Cancelar la desvinculación
Al tocar «Cancelar» en un chat privado vinculado, el bot SHALL quitar los botones del mensaje y
responder «Listo, este chat sigue vinculado a tu cuenta de FinanceApp.», sin cambiar la vinculación
ni la conversación con el asistente.

#### Scenario: Cancelar tras el comando
- **WHEN** Ana toca Cancelar en el mensaje de confirmación del chat 777001
- **THEN** responde 200
- **AND** `GET /api/users/me` de Ana devuelve `telegramLinked` `true`
- **AND** el bot quita los botones y envía el texto de cancelado

## MODIFIED Requirements

### Requirement: Un botón solo actúa sobre un grupo pendiente del chat
Un botón de un grupo que ya no tiene pendientes del usuario del chat (ya se confirmó, se descartó, se
resolvió desde la web, o es de otro usuario) SHALL responder «Esos movimientos ya no están
pendientes.», quitar los botones y no cambiar nada. Un botón con datos que el bot no reconoce no SHALL
hacer nada más que cerrar la espera. En todos los casos el bot SHALL cerrar la espera del botón.

#### Scenario: Confirmar dos veces
- **WHEN** Ana toca Confirmar en un grupo que ya confirmó
- **THEN** responde 200
- **AND** el bot envía el texto de ya no están pendientes y los movimientos no cambian

#### Scenario: Grupo de otro usuario
- **WHEN** desde el chat de Ana llega un botón Confirmar con el id de un grupo pendiente de otro
  usuario
- **THEN** el bot envía el texto de ya no están pendientes y ese grupo sigue pendiente

#### Scenario: Datos desconocidos
- **WHEN** llega un botón cuyos datos no son de Confirmar ni de Descartar con un id de grupo, ni los
  de Desvincular o Cancelar
- **THEN** responde 200, el bot cierra la espera y no envía ningún mensaje

#### Scenario: Botón de un chat sin vincular
- **WHEN** llega un botón Confirmar, Desvincular o Cancelar de un chat privado que ya no está
  vinculado
- **THEN** nada cambia y el bot envía el texto fijo de chat sin vincular

#### Scenario: Botón de un mensaje que Telegram ya no entrega
- **WHEN** llega un botón sin el mensaje al que pertenece
- **THEN** responde 200, el bot cierra la espera y no cambia nada

### Requirement: El chat recibe un aviso al desvincularse
Cuando un chat que estaba vinculado se desvincula desde la cuenta —por `DELETE /api/users/me/telegram`
o por cambiar o borrar el `phone` en `PATCH /api/users/me`— o desde el bot con el botón Desvincular, el
bot SHALL enviarle, en ese chat, el texto fijo «Este chat se desvinculó de tu cuenta de FinanceApp.
Para volver a vincularlo, escríbeme y comparte tu número.», sin botones. Un chat que no estaba
vinculado MUST NOT recibir aviso.

#### Scenario: Desvinculado desde el perfil
- **WHEN** el usuario del chat privado 777001 pide `DELETE /api/users/me/telegram`
- **THEN** el bot envía al chat 777001 el aviso fijo, sin botones

#### Scenario: Desvinculado desde el bot
- **WHEN** el usuario del chat privado 777001 toca Desvincular tras `/desvincular`
- **THEN** el bot envía al chat 777001 el mismo aviso fijo, sin botones

#### Scenario: Mensaje después del aviso
- **WHEN** tras el aviso llega un mensaje de texto del chat 777001
- **THEN** el bot responde con el texto de chat sin vincular y el botón para compartir el contacto
- **AND** el asistente no recibe el mensaje

#### Scenario: Chat guardado con un teléfono que ya no está admitido
- **WHEN** un usuario con un chat guardado y su `phone` fuera de la lista de admitidos pide `DELETE /api/users/me/telegram`
- **THEN** el bot no envía ningún aviso
