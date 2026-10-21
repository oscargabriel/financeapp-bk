## MODIFIED Requirements

### Requirement: Cuándo se olvida la conversación
Un mensaje que no termina en una aclaración de alta SHALL borrar la conversación de ese usuario y
canal: al registrar, al responder una consulta, con `UNSUPPORTED` o con la aclaración de una consulta.
Una falla del modelo SHALL dejarla como estaba. Desvincular el chat de Telegram de un usuario, desde
el perfil, al cambiar o borrar su `phone` o desde el bot con el botón Desvincular, SHALL borrar su
conversación del canal de Telegram y MUST NOT tocar la del chat web. El mensaje que sigue a un olvido
llega al modelo sin conversación.

#### Scenario: Al registrar
- **WHEN** la respuesta a una aclaración registra el gasto
- **THEN** el usuario queda sin conversación en ese canal, y un mensaje siguiente que solo diga una cuenta llega al modelo sin nada del anterior

#### Scenario: Al responder una consulta
- **WHEN** tras una aclaración el usuario pide su saldo
- **THEN** la respuesta es `GET_BALANCE` y el usuario queda sin conversación en ese canal

#### Scenario: Otro gasto completo
- **WHEN** tras una aclaración el usuario manda otro gasto con todos sus datos
- **THEN** se registra ese gasto, no el anterior, y el usuario queda sin conversación en ese canal

#### Scenario: Un mensaje no soportado
- **WHEN** tras una aclaración el modelo no llama ninguna función
- **THEN** la respuesta es `UNSUPPORTED` y el usuario queda sin conversación en ese canal

#### Scenario: El modelo falla
- **WHEN** tras una aclaración el modelo responde un error
- **THEN** la respuesta es 502 `EXTERNAL_SERVICE_ERROR` y la conversación sigue disponible para el mensaje siguiente

#### Scenario: Al desvincular el chat de Telegram
- **WHEN** el usuario tiene una conversación en el bot, pide `DELETE /api/users/me/telegram`, vuelve a vincular el chat y responde la aclaración por el bot
- **THEN** la respuesta llega al modelo sin conversación y no se registra el movimiento de la aclaración

#### Scenario: Al desvincular desde el bot
- **WHEN** el usuario tiene una conversación en el bot, manda `/desvincular`, toca Desvincular, vuelve a vincular el chat y responde la aclaración por el bot
- **THEN** la respuesta llega al modelo sin conversación y no se registra el movimiento de la aclaración

#### Scenario: La del chat web sigue
- **WHEN** el usuario tiene una conversación en el chat web y desvincula el chat de Telegram
- **THEN** la conversación del chat web sigue disponible para el mensaje siguiente de ese canal
