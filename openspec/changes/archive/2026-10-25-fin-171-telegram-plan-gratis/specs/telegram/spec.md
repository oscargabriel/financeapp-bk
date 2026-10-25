## ADDED Requirements

### Requirement: Un chat vinculado a un usuario gratis no recibe respuesta
Cuando el usuario de un chat privado vinculado tiene el plan efectivo `FREE`, consultado en cada
update, el bot MUST NOT responder a ningún mensaje ni botón de ese chat, y nada de lo que llegue SHALL
pasar al asistente ni cambiar datos. El webhook SHALL responder 200 y el update SHALL quedar anotado
como atendido. Esta regla SHALL aplicarse antes que cualquier otra de un chat vinculado.

#### Scenario: Texto de un usuario gratis
- **WHEN** llega del chat 777020, vinculado a Bea, que es gratis, un texto que el asistente
  interpretaría como un gasto
- **THEN** responde 200
- **AND** el bot no envía nada, el asistente no recibe el mensaje y
  `GET /api/transactions/pending` de Bea no trae ningún movimiento nuevo

#### Scenario: Foto o nota de voz de un usuario gratis
- **WHEN** Bea manda una foto o una nota de voz desde el chat 777020
- **THEN** el bot no descarga el archivo, no envía nada y el asistente no recibe nada

#### Scenario: Comandos y contacto de un usuario gratis
- **WHEN** Bea manda `/start`, `/desvincular` o comparte un contacto desde el chat 777020
- **THEN** el bot no envía nada y el chat sigue vinculado a Bea

#### Scenario: Botones de un usuario gratis
- **WHEN** Bea toca Confirmar, Descartar, Desvincular o Cancelar en un mensaje del chat 777020
- **THEN** el bot solo cierra la espera del botón, sin texto, y no envía nada
- **AND** el grupo sigue pendiente, el chat sigue vinculado y el mensaje conserva sus botones

#### Scenario: Chat que no cuenta como vinculado
- **WHEN** el chat 777020 está guardado para Bea, gratis, pero su teléfono sale de la lista de
  admitidos, y llega un texto de ese chat
- **THEN** el bot envía el texto fijo de chat sin vincular con el botón

#### Scenario: Cortesía vencida
- **WHEN** la cortesía de Ana vence y llega un texto de su chat 777001
- **THEN** el bot no envía nada y el asistente no recibe el mensaje

### Requirement: El vínculo de un usuario gratis se conserva
Que el usuario de un chat vinculado sea gratis MUST NOT cambiar la vinculación: el chat SHALL seguir
guardado y `GET /api/users/me` SHALL seguir trayendo `telegramLinked` `true`. Cuando el usuario vuelve
a tener acceso total, el siguiente update de ese chat SHALL atenderse como el de un chat vinculado,
sin volver a vincular.

#### Scenario: El perfil tras un mensaje sin respuesta
- **WHEN** Bea, gratis, manda un texto desde el chat 777020 y después pide `GET /api/users/me`
- **THEN** la respuesta trae `telegramLinked` `true` y `plan` `FREE`

#### Scenario: Vuelta a pago
- **WHEN** Bea, gratis y vinculada al chat 777020, recibe una cortesía y manda `/start` desde ese chat
- **THEN** el bot envía «Hola, Bea. Este chat ya está vinculado a tu cuenta de FinanceApp.»

### Requirement: Un usuario gratis no vincula el chat
Cuando un chat privado sin vincular comparte el contacto propio con un teléfono que lo vincularía, y
ese usuario tiene el plan efectivo `FREE`, el bot MUST NOT vincular el chat y SHALL responder
«Telegram requiere acceso total.», quitando el botón. Los rechazos de *Una vinculación rechazada no
revela el motivo* se deciden antes, con su texto genérico: este texto solo sale con un teléfono
admitido que es el `phone` de exactamente un usuario activo.

#### Scenario: Contacto propio de un usuario gratis
- **WHEN** Bea, gratis, con `phone` `+573009990007` admitido y sin chat vinculado, comparte su
  contacto propio desde el chat privado 777020
- **THEN** responde 200
- **AND** el bot envía «Telegram requiere acceso total.» quitando el botón
- **AND** `GET /api/users/me` de Bea trae `telegramLinked` `false`

#### Scenario: Teléfono no admitido de un usuario gratis
- **WHEN** llega el contacto propio con el teléfono, sin admitir, de un usuario activo gratis
- **THEN** el bot envía «No pude vincular este chat con ese número.» y el chat no queda vinculado

#### Scenario: Vincular tras volver a pago
- **WHEN** Bea recibe una cortesía y vuelve a compartir su contacto propio desde el chat 777020
- **THEN** el chat queda vinculado a Bea y el bot envía «Hola, Bea. Este chat quedó vinculado a tu
  cuenta de FinanceApp.»

## MODIFIED Requirements

### Requirement: Vincular el chat con el contacto propio
Un chat privado sin vincular que comparte un contacto SHALL quedar vinculado al usuario cuando el
contacto es el propio del que escribe (su `user_id` es el `from.id` del mensaje), su teléfono, con
el `+` agregado si no lo trae, está en la lista de admitidos, es el `phone` de exactamente un
usuario activo y ese usuario tiene acceso total (plan efectivo `PAID`). El bot SHALL responder
«Hola, <nombre>. Este chat quedó vinculado a tu cuenta de FinanceApp.» y quitar el botón.

#### Scenario: Contacto propio con teléfono admitido
- **WHEN** el usuario activo Ana, con acceso total y `phone` `+573009990001` admitido, comparte su
  contacto propio desde el chat privado 777001 con `phone_number` `573009990001`
- **THEN** responde 200
- **AND** el chat 777001 queda vinculado a Ana y el bot le envía «Hola, Ana. Este chat quedó
  vinculado a tu cuenta de FinanceApp.» quitando el botón
- **AND** el perfil de Ana trae `telegramLinked` `true`

#### Scenario: El usuario ya tenía otro chat
- **WHEN** Ana, vinculada al chat 777001, comparte su contacto propio desde un chat privado nuevo
  777009
- **THEN** el chat 777009 queda vinculado a Ana y el 777001 deja de estarlo

#### Scenario: El chat estaba vinculado a un usuario que perdió el acceso
- **WHEN** el chat 777001 está guardado para un usuario cuyo `phone` ya no está admitido, y desde
  ese chat se comparte el contacto propio de otro usuario activo con acceso total y teléfono admitido
- **THEN** el chat queda vinculado al segundo usuario y el primero ya no lo tiene
