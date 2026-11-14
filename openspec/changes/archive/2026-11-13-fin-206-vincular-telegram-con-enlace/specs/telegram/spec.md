## ADDED Requirements

### Requirement: Abrir el enlace del perfil en el bot
El texto `/start <token>` en un chat privado, vinculado o no, SHALL asociar al chat el pedido de
vinculación de ese token si existe, está vigente y ningún otro chat lo abrió antes, y responder «Comparte
tu número con el botón de abajo para terminar de vincular este chat.» con el botón para compartir el
contacto. Abrirlo otra vez desde el mismo chat SHALL responder igual. El chat SHALL quedar solo con
el último pedido que abrió. No SHALL cambiar la vinculación.

#### Scenario: Enlace vigente en un chat sin vincular
- **WHEN** Ana pide el enlace y desde el chat privado 777001, sin vincular, llega `/start <token>`
- **THEN** responde 200
- **AND** el bot envía el texto de enlace aceptado con el botón «Compartir mi número»
- **AND** `GET /api/users/me` de Ana sigue trayendo `telegramLinked` `false`

#### Scenario: Enlace vigente en un chat vinculado a otra cuenta
- **WHEN** el chat 777001 está vinculado a otra cuenta y llega `/start <token>` con el token vigente de Ana
- **THEN** el bot envía el texto de enlace aceptado con el botón, y el chat sigue vinculado a la otra cuenta

#### Scenario: El mismo enlace abierto dos veces desde el mismo chat
- **WHEN** el chat 777001 ya abrió el enlace de Ana y vuelve a llegar `/start <token>` desde ese chat
- **THEN** el bot envía otra vez el texto de enlace aceptado con el botón

#### Scenario: El chat abre los enlaces de dos cuentas
- **WHEN** Carlos pide su enlace, después Ana pide el suyo, el chat 777001 abre el de Ana, después el de Carlos, y comparte el contacto propio de Carlos
- **THEN** el chat 777001 queda vinculado a Carlos
- **AND** el pedido de Ana queda sin chat: compartir desde 777001 el contacto de Ana ya no lo vincula

### Requirement: Un enlace que no sirve se rechaza
Si el token de `/start <token>` no existe, venció, ya se usó, lo reemplazó un pedido nuevo o lo abrió
otro chat, el bot SHALL responder «Este enlace ya no sirve. Pide uno nuevo desde tu perfil en la web.»
quitando el botón, y no SHALL cambiar ningún pedido ni la vinculación. El mensaje no SHALL llegar al
asistente.

#### Scenario: Token que no existe
- **WHEN** llega `/start abc123` desde el chat privado 777001
- **THEN** responde 200
- **AND** el bot envía el texto de enlace que no sirve

#### Scenario: Token vencido
- **WHEN** llega `/start <token>` con un token pedido hace más de 10 minutos
- **THEN** el bot envía el texto de enlace que no sirve

#### Scenario: Token abierto por otro chat
- **WHEN** el chat 777001 abrió el enlace de Ana y llega `/start <token>` con el mismo token desde el chat 777002
- **THEN** el bot envía al chat 777002 el texto de enlace que no sirve
- **AND** el pedido sigue asociado al chat 777001

#### Scenario: Token ya usado
- **WHEN** Ana vinculó su chat con un enlace y llega otra vez `/start <token>` con ese token
- **THEN** el bot envía el texto de enlace que no sirve

#### Scenario: Token de un usuario desactivado
- **WHEN** llega `/start <token>` con el token vigente de un usuario que después se desactivó
- **THEN** el bot envía el texto de enlace que no sirve

### Requirement: Un número vinculado en otra cuenta la desvincula
Al vincular un chat a un usuario, cualquier otro usuario que tenga un chat vinculado con el mismo
`phone`, o el mismo chat, SHALL quedar desvinculado, y el bot SHALL enviar a ese chat el aviso de
desvinculación en el idioma de ese otro usuario. Un fallo del aviso MUST NOT deshacer la vinculación.
Dos usuarios con el chat vinculado MUST NOT compartir el `phone`.

#### Scenario: Otra cuenta con el mismo celular y el chat vinculado
- **WHEN** Carlos tiene el chat 777030 vinculado y el `phone` `+573009990001`, que también es el de Ana, y Ana vincula el chat 777001 con su enlace
- **THEN** el chat 777001 queda vinculado a Ana
- **AND** `GET /api/users/me` de Carlos trae `telegramLinked` `false` y el mismo `phone`
- **AND** el bot envía al chat 777030 el aviso de desvinculación

#### Scenario: El chat estaba vinculado a otra cuenta
- **WHEN** el chat 777001 está vinculado a Carlos, que tiene otro `phone`, y Ana lo vincula con su enlace
- **THEN** el chat queda vinculado a Ana, Carlos queda con `telegramLinked` `false` y el bot envía al chat 777001 el aviso para Carlos antes del saludo para Ana

#### Scenario: Telegram rechaza el aviso a la otra cuenta
- **WHEN** Ana vincula su chat, Carlos queda desvinculado y la Bot API rechaza el aviso a Carlos
- **THEN** el chat queda vinculado a Ana y el bot le envía el saludo de chat recién vinculado

### Requirement: Un número que no es el de la cuenta del enlace no vincula
Con el enlace abierto y el contacto propio, si su teléfono no tiene formato E.164 tras agregarle el
`+` o no es el `phone` del usuario del enlace, el bot SHALL responder «Ese número no es el celular de
la cuenta que pidió el enlace. Revisa el celular de tu perfil y vuelve a compartirlo.» con el botón,
sin vincular el chat ni borrar el pedido.

#### Scenario: Otro número
- **WHEN** Ana abrió su enlace desde el chat 777001 y comparte su contacto propio con un teléfono que no es su `phone`
- **THEN** responde 200
- **AND** el bot envía el texto de número distinto con el botón y el chat no queda vinculado
- **AND** compartir después el contacto con el `phone` de Ana vincula el chat

#### Scenario: Teléfono sin formato E.164
- **WHEN** Ana abrió su enlace y comparte su contacto propio con `phone_number` `12345`
- **THEN** el bot envía el texto de número distinto con el botón y el chat no queda vinculado

#### Scenario: Ana cambia el celular del perfil con el enlace abierto
- **WHEN** Ana abrió su enlace, cambia su `phone` en el perfil a otro admitido y comparte su contacto con el `phone` nuevo
- **THEN** el chat queda vinculado a Ana: se compara con el `phone` que tiene al compartir

### Requirement: Un celular sin admitir no vincula
Con el enlace abierto y el contacto propio con el `phone` del usuario del enlace, si ese `phone` ya no
está en la lista de admitidos, el bot SHALL responder «No pude vincular este chat con ese número.»,
quitando el botón, sin vincular el chat. El pedido de un usuario desactivado deja de contar como
enlace abierto.

#### Scenario: Teléfono no admitido
- **WHEN** Ana abrió su enlace, su `phone` sale de la lista de admitidos y comparte su contacto propio con ese `phone`
- **THEN** responde 200
- **AND** el bot envía «No pude vincular este chat con ese número.» y el chat no queda vinculado

#### Scenario: Usuario desactivado tras abrir el enlace
- **WHEN** Ana abrió su enlace, se desactiva y comparte su contacto propio
- **THEN** el bot envía el texto de chat sin vincular, sin botón, y el chat no queda vinculado

## MODIFIED Requirements

### Requirement: Un chat sin vincular recibe una respuesta fija
Un mensaje de un chat privado que no está vinculado a un usuario, y que no abrió un enlace vigente,
SHALL recibir del bot, en ese mismo chat, el texto «Este chat todavía no está vinculado a una cuenta
de FinanceApp. Para vincularlo, pide el enlace desde tu perfil en la web.», quitando el botón. Si el
chat abrió un enlace vigente, SHALL recibir otra vez el texto de enlace aceptado con el botón. El
mensaje no SHALL llegar al asistente ni al modelo.

#### Scenario: Mensaje de texto de un chat sin vincular
- **WHEN** llega, con el secreto correcto, un update con un mensaje de texto del chat privado 123456
  sin vincular
- **THEN** responde 200
- **AND** el bot envía al chat 123456 el texto fijo de chat sin vincular, sin botón
- **AND** el asistente no recibe el mensaje

#### Scenario: Mensaje sin texto de un chat sin vincular
- **WHEN** llega, con el secreto correcto, un update con un mensaje sin texto ni contacto (una foto,
  un audio) del chat privado 123456 sin vincular
- **THEN** responde 200
- **AND** el bot envía al chat 123456 el texto fijo de chat sin vincular, sin botón

#### Scenario: Contacto propio sin enlace
- **WHEN** el chat privado 777001, sin vincular y sin enlace abierto, comparte el contacto propio con
  el `phone` admitido de Ana, activa y con acceso total
- **THEN** responde 200
- **AND** el bot envía el texto fijo de chat sin vincular, sin botón, y el chat no queda vinculado

#### Scenario: Texto tras abrir el enlace
- **WHEN** el chat 123456 abrió el enlace vigente de Ana y llega de ese chat un texto en lugar del contacto
- **THEN** el bot envía otra vez el texto de enlace aceptado con el botón para compartir el contacto
- **AND** el asistente no recibe el mensaje

### Requirement: Vincular el chat con el contacto propio
Un chat privado que abrió un enlace vigente y comparte un contacto SHALL quedar vinculado al usuario
del enlace cuando el contacto es el propio del que escribe (su `user_id` es el `from.id`), su
teléfono, con el `+` agregado si no lo trae, es el `phone` de ese usuario, el `phone` está admitido,
el usuario sigue activo y tiene acceso total. El pedido SHALL borrarse, y el bot SHALL responder «Hola,
<nombre>. Este chat quedó vinculado a tu cuenta de FinanceApp.» y quitar el botón.

#### Scenario: Contacto propio con teléfono admitido
- **WHEN** Ana, en `COURTESY` y con `phone` `+573009990001` admitido, abrió su enlace desde el chat
  privado 777001 y comparte su contacto propio con `phone_number` `573009990001`
- **THEN** responde 200
- **AND** el chat 777001 queda vinculado a Ana y el bot le envía «Hola, Ana. Este chat quedó
  vinculado a tu cuenta de FinanceApp.» quitando el botón
- **AND** el perfil de Ana trae `telegramLinked` `true`

#### Scenario: El usuario ya tenía otro chat
- **WHEN** Ana, vinculada al chat 777001, abre un enlace nuevo desde el chat privado 777009 y comparte
  su contacto propio
- **THEN** el chat 777009 queda vinculado a Ana y el 777001 deja de estarlo, sin aviso

#### Scenario: El chat estaba vinculado a un usuario que perdió el acceso
- **WHEN** el chat 777001 está guardado para un usuario cuyo `phone` ya no está admitido, y desde
  ese chat se abre el enlace de otro usuario activo con acceso total y se comparte su contacto propio
- **THEN** el chat queda vinculado al segundo usuario y el primero ya no lo tiene

#### Scenario: El enlace no se usa dos veces
- **WHEN** Ana vinculó el chat 777001 con su enlace y vuelve a compartir el contacto desde ese chat
- **THEN** el bot envía el saludo de chat ya vinculado y el chat sigue vinculado a Ana

### Requirement: Un contacto ajeno no vincula
Si el contacto compartido en un chat que abrió un enlace vigente no es el propio del que escribe (no
trae `user_id`, o es distinto del `from.id` del mensaje, como en un contacto reenviado o uno de la
agenda), el bot SHALL responder «Solo puedo vincular este chat con tu propio número. Compártelo con el
botón de abajo.», con el botón para compartir el contacto, y no SHALL vincular el chat ni borrar el
pedido.

#### Scenario: Contacto reenviado
- **WHEN** desde el chat privado 777001, con `from.id` 777001 y el enlace de Ana abierto, llega un
  contacto con `user_id` 888002 y el teléfono de Ana
- **THEN** responde 200
- **AND** el bot envía el texto de contacto ajeno con el botón y el chat no queda vinculado

#### Scenario: Contacto sin user_id
- **WHEN** llega un contacto sin `user_id` a un chat privado sin vincular que abrió un enlace vigente
- **THEN** el bot envía el texto de contacto ajeno con el botón y el chat no queda vinculado


### Requirement: Un chat vinculado depende de la lista de admitidos
En cada mensaje, un chat SHALL contar como vinculado solo si el usuario que lo tiene está activo y su
`phone` sigue en la lista de admitidos. Si no, el mensaje SHALL atenderse como el de un chat sin
vincular, desde ese mismo mensaje.

#### Scenario: El teléfono sale de la lista
- **WHEN** el chat 777001 está vinculado a Ana, se quita su teléfono de la lista y llega un mensaje
  de texto de ese chat
- **THEN** el bot envía el texto fijo de chat sin vincular, sin botón
- **AND** el perfil de Ana trae `telegramLinked` `false`

#### Scenario: El usuario se desactiva
- **WHEN** el chat 777001 está vinculado a un usuario que se desactiva y llega un mensaje de ese chat
- **THEN** el bot envía el texto fijo de chat sin vincular, sin botón

### Requirement: Un chat vinculado recibe un saludo fijo
Un chat privado vinculado que manda `/start` sin parámetro, o que comparte un contacto sin haber abierto
un enlace vigente, SHALL recibir «Hola, <nombre>. Este chat ya está vinculado a tu cuenta de
FinanceApp.», sin botón. Ese mensaje no SHALL llegar al asistente ni cambiar la vinculación. `/start
<token>` sigue *Abrir el enlace del perfil en el bot* aunque el chat esté vinculado.

#### Scenario: Mensaje de texto de un chat vinculado
- **WHEN** llega el texto `/start` del chat 777001, vinculado a Ana
- **THEN** responde 200
- **AND** el bot envía «Hola, Ana. Este chat ya está vinculado a tu cuenta de FinanceApp.»
- **AND** el asistente no recibe el mensaje

#### Scenario: Contacto de otro usuario en un chat vinculado
- **WHEN** desde el chat 777001, vinculado a Ana y sin enlace abierto, se comparte el contacto propio
  con el teléfono admitido de otro usuario activo
- **THEN** el bot envía el saludo de chat vinculado a Ana y el chat sigue vinculado a Ana

### Requirement: El chat recibe un aviso al desvincularse
Cuando un chat que estaba vinculado se desvincula desde la cuenta —por `DELETE /api/users/me/telegram`
o por cambiar o borrar el `phone` en `PATCH /api/users/me`—, desde el bot con el botón Desvincular, o
porque su número o su chat se vinculó en otra cuenta, el bot SHALL enviarle, en ese chat, «Este chat
se desvinculó de tu cuenta de FinanceApp. Para volver a vincularlo, pide el enlace desde tu perfil en
la web.», sin botones. Un chat que no estaba vinculado MUST NOT recibir aviso.

#### Scenario: Desvinculado desde el perfil
- **WHEN** el usuario del chat privado 777001 pide `DELETE /api/users/me/telegram`
- **THEN** el bot envía al chat 777001 el aviso fijo, sin botones

#### Scenario: Desvinculado desde el bot
- **WHEN** el usuario del chat privado 777001 toca Desvincular tras `/desvincular`
- **THEN** el bot envía al chat 777001 el mismo aviso fijo, sin botones

#### Scenario: Mensaje después del aviso
- **WHEN** tras el aviso llega un mensaje de texto del chat 777001
- **THEN** el bot responde con el texto de chat sin vincular, sin botón
- **AND** el asistente no recibe el mensaje

#### Scenario: Chat guardado con un teléfono que ya no está admitido
- **WHEN** un usuario con un chat guardado y su `phone` fuera de la lista de admitidos pide `DELETE /api/users/me/telegram`
- **THEN** el bot no envía ningún aviso

### Requirement: El comando /desvincular pide confirmación
El texto `/desvincular`, con o sin algo después de un espacio, en un chat privado vinculado SHALL
recibir «¿Quieres desvincular este chat de tu cuenta de FinanceApp? Para volver a vincularlo tendrás
que pedir el enlace desde tu perfil.» con dos botones inline, «Desvincular» y «Cancelar». Ese mensaje
MUST NOT llegar al asistente ni cambiar la vinculación.

#### Scenario: Comando en un chat vinculado
- **WHEN** llega el texto `/desvincular` del chat 777001, vinculado a Ana
- **THEN** responde 200
- **AND** el bot envía el texto de confirmación con los botones Desvincular y Cancelar
- **AND** el asistente no recibe el mensaje y el chat sigue vinculado a Ana

#### Scenario: Comando en un chat sin vincular
- **WHEN** llega el texto `/desvincular` del chat privado 123456, sin vincular y sin enlace abierto
- **THEN** responde 200
- **AND** el bot envía el texto fijo de chat sin vincular, sin botón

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
- **WHEN** tras desvincular desde el bot, Ana pide el enlace, lo abre desde el mismo chat y comparte su contacto propio
- **THEN** el chat vuelve a quedar vinculado a Ana

#### Scenario: La base falla al desvincular
- **WHEN** Ana toca Desvincular y no se puede quitar el chat
- **THEN** el bot envía el texto de reintentar, los botones quedan y no envía el aviso

### Requirement: Un chat vinculado a un usuario gratis no recibe respuesta
Cuando el usuario de un chat privado vinculado tiene el plan efectivo `FREE`, consultado en cada
update, el bot MUST NOT responder a ningún mensaje ni botón de ese chat, y nada SHALL pasar al
asistente ni cambiar datos. El webhook SHALL responder 200 y el update SHALL quedar anotado como
atendido. Esta regla SHALL aplicarse antes que cualquier otra de un chat vinculado, salvo `/start
<token>` y el contacto compartido con un enlace abierto, que siguen la vinculación.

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
- **WHEN** Bea manda `/start`, `/desvincular` o comparte un contacto sin enlace abierto desde el chat 777020
- **THEN** el bot no envía nada y el chat sigue vinculado a Bea

#### Scenario: Botones de un usuario gratis
- **WHEN** Bea toca Confirmar, Descartar, Desvincular o Cancelar en un mensaje del chat 777020
- **THEN** el bot solo cierra la espera del botón, sin texto, y no envía nada
- **AND** el grupo sigue pendiente, el chat sigue vinculado y el mensaje conserva sus botones

#### Scenario: Chat que no cuenta como vinculado
- **WHEN** el chat 777020 está guardado para Bea, gratis, pero su teléfono sale de la lista de
  admitidos, y llega un texto de ese chat
- **THEN** el bot envía el texto fijo de chat sin vincular, sin botón

#### Scenario: Cortesía vencida
- **WHEN** la cortesía de Ana vence y llega un texto de su chat 777001
- **THEN** el bot no envía nada y el asistente no recibe el mensaje

### Requirement: Un usuario gratis no vincula el chat
Cuando el contacto propio compartido con un enlace abierto vincularía el chat y el usuario del enlace
tiene el plan efectivo `FREE`, el bot MUST NOT vincular el chat ni borrar el pedido y SHALL responder
«Telegram requiere acceso total.», quitando el botón. Los rechazos de *Una vinculación rechazada no
revela el motivo* se deciden antes, con su texto.

#### Scenario: Contacto propio de un usuario gratis
- **WHEN** Bea pidió el enlace con una cortesía, la cortesía vence, y Bea comparte su contacto propio
  desde el chat 777020 que abrió el enlace
- **THEN** responde 200
- **AND** el bot envía «Telegram requiere acceso total.» quitando el botón
- **AND** `GET /api/users/me` de Bea trae `telegramLinked` `false`

#### Scenario: Teléfono no admitido de un usuario gratis
- **WHEN** el usuario del enlace es gratis y su `phone` salió de la lista de admitidos
- **THEN** el bot envía «No pude vincular este chat con ese número.» y el chat no queda vinculado

#### Scenario: Vincular tras volver a pago
- **WHEN** Bea recibe otra cortesía con el enlace aún vigente y vuelve a compartir su contacto propio
- **THEN** el chat queda vinculado a Bea y el bot envía «Hola, Bea. Este chat quedó vinculado a tu
  cuenta de FinanceApp.»

### Requirement: Un chat sin vincular responde en el idioma de Telegram
Un update de un chat no privado, o de uno privado sin vincular y sin enlace abierto, SHALL recibir sus
textos fijos en inglés si el `from.language_code` empieza por `en`, y en español con cualquier otro
valor o sin él. Con un enlace abierto, todo lo que responde el bot hasta vincular, y el botón, SHALL
salir en el idioma guardado del usuario del enlace.

#### Scenario: Chat sin vincular en inglés
- **WHEN** llega un texto del chat privado 123456, sin vincular, con `from.language_code` `en-US`
- **THEN** el bot envía «This chat is not linked to a FinanceApp account yet. To link it, request the
  link from your profile on the web.»

#### Scenario: Código que no es inglés
- **WHEN** llega un texto del chat privado 123456, sin vincular, con `from.language_code` `pt-BR`
- **THEN** el bot envía el texto fijo de chat sin vincular en español

#### Scenario: Sin language_code
- **WHEN** llega un texto del chat privado 123456, sin vincular, sin `from` o sin
  `from.language_code`
- **THEN** el bot envía el texto fijo de chat sin vincular en español

#### Scenario: Grupo en inglés
- **WHEN** llega un mensaje de un grupo con `from.language_code` `en`
- **THEN** el bot envía «This bot only works in private chats.»

#### Scenario: Botón en un chat sin vincular
- **WHEN** se toca un botón en el chat privado 123456, sin vincular, con
  `callback_query.from.language_code` `en`
- **THEN** el bot envía el texto fijo de chat sin vincular en inglés

#### Scenario: Enlace que no sirve en inglés
- **WHEN** llega `/start abc123` del chat privado 123456 con `from.language_code` `en`
- **THEN** el bot envía «This link no longer works. Request a new one from your profile on the web.»

#### Scenario: Enlace de un usuario en inglés desde un Telegram en español
- **WHEN** el chat privado 123456, con `from.language_code` `es`, abre el enlace vigente de Ana, con
  idioma `en`
- **THEN** el bot envía «Share your number with the button below to finish linking this chat.» con el
  botón «Share my number»

#### Scenario: Vincular a un usuario en inglés desde un Telegram en español
- **WHEN** el chat privado 123456, con `from.language_code` `es`, abrió el enlace de Ana, con idioma
  `en` y acceso total, y comparte su contacto propio con el `phone` de Ana
- **THEN** el chat queda vinculado y el bot envía «Hi, Ana. This chat is now linked to your
  FinanceApp account.»

#### Scenario: Usuario gratis en inglés
- **WHEN** el chat privado 123456, con `from.language_code` `es`, abrió el enlace de Bea, que pasó a
  gratis y tiene idioma `en`, y comparte su contacto propio
- **THEN** el chat no se vincula y el bot envía «Telegram requires full access.»

### Requirement: Los textos del bot en inglés
En inglés, el bot SHALL enviar, en lugar de cada texto español de esta spec, el inglés que le
corresponde en la tabla del escenario *Tabla de los textos*.

#### Scenario: Tabla de los textos
- **WHEN** el bot responde en inglés
- **THEN** cada texto español sale como el inglés de su fila:

| Español | Inglés |
|---|---|
| Este bot solo atiende chats privados. | This bot only works in private chats. |
| Este chat todavía no está vinculado a una cuenta de FinanceApp. Para vincularlo, pide el enlace desde tu perfil en la web. | This chat is not linked to a FinanceApp account yet. To link it, request the link from your profile on the web. |
| Comparte tu número con el botón de abajo para terminar de vincular este chat. | Share your number with the button below to finish linking this chat. |
| Este enlace ya no sirve. Pide uno nuevo desde tu perfil en la web. | This link no longer works. Request a new one from your profile on the web. |
| Solo puedo vincular este chat con tu propio número. Compártelo con el botón de abajo. | I can only link this chat with your own number. Share it with the button below. |
| Ese número no es el celular de la cuenta que pidió el enlace. Revisa el celular de tu perfil y vuelve a compartirlo. | That number is not the phone of the account that requested the link. Check the phone in your profile and share it again. |
| No pude vincular este chat con ese número. | I could not link this chat with that number. |
| Telegram requiere acceso total. | Telegram requires full access. |
| Hola, <nombre>. Este chat ya está vinculado a tu cuenta de FinanceApp. | Hi, <nombre>. This chat is already linked to your FinanceApp account. |
| Hola, <nombre>. Este chat quedó vinculado a tu cuenta de FinanceApp. | Hi, <nombre>. This chat is now linked to your FinanceApp account. |
| No pude procesar tu mensaje. Intenta de nuevo en un momento. | I could not process your message. Try again in a moment. |
| Solo entiendo texto, notas de voz, audios y fotos. | I only understand text, voice notes, audio and photos. |
| No pude leer ese archivo. Manda una foto o una nota de voz de hasta 5 MB. | I could not read that file. Send a photo or a voice note of up to 5 MB. |
| Esos movimientos ya no están pendientes. | Those transactions are no longer pending. |
| No pude guardar los movimientos ahora. Intenta de nuevo o revísalos en Pendientes de la web. | I could not save the transactions now. Try again or review them in Pending on the web. |
| Descarté los movimientos. No se guardó nada. | I discarded the transactions. Nothing was saved. |
| Listo, guardé 1 movimiento. / Listo, guardé N movimientos. | Done, I saved 1 transaction. / Done, I saved N transactions. |
| ¿Quieres desvincular este chat de tu cuenta de FinanceApp? Para volver a vincularlo tendrás que pedir el enlace desde tu perfil. | Do you want to unlink this chat from your FinanceApp account? To link it again you will have to request the link from your profile. |
| Listo, este chat sigue vinculado a tu cuenta de FinanceApp. | Done, this chat is still linked to your FinanceApp account. |
| Este chat se desvinculó de tu cuenta de FinanceApp. Para volver a vincularlo, pide el enlace desde tu perfil en la web. | This chat was unlinked from your FinanceApp account. To link it again, request the link from your profile on the web. |
| Registré 1 movimiento sin confirmar: / Registré N movimientos sin confirmar: | I registered 1 unconfirmed transaction: / I registered N unconfirmed transactions: |
| Si no los confirmas aquí, quedan en Pendientes de la web. | If you do not confirm them here, they stay in Pending on the web. |
| Gasto, Ingreso, Transferencia | Expense, Income, Transfer |
| Cuenta:, Categoría:, Monto:, Descripción:, Fecha: | Account:, Category:, Amount:, Description:, Date: |
| Del <desde> al <hasta> | From <desde> to <hasta> |
| Ingresos:, Gastos:, Neto:, Neto desde siempre:, Cuentas: | Income:, Expenses:, Net:, All-time net:, Accounts: |
| <monto> disponible | <monto> available |
| 1 movimiento / N movimientos | 1 transaction / N transactions |
| y N más. | and N more. |
| La lista completa está en la web. | The full list is on the web. |
| Botones: Compartir mi número, Confirmar, Descartar, Desvincular, Cancelar | Buttons: Share my number, Confirm, Discard, Unlink, Cancel |

#### Scenario: Saldo en inglés
- **WHEN** Ana, con idioma `en`, `dateFormat` `dmy` y `numberFormat` `comma-dot`, pregunta su saldo del
  01/10/2026 al 28/10/2026
- **THEN** el bot envía «From 01/10/2026 to 28/10/2026:» seguido de «Income: », «Expenses: »,
  «Net: », «All-time net: » con los montos en `comma-dot`, y «Accounts:» con una línea por
  cuenta

#### Scenario: Tarjeta con cupo en inglés
- **WHEN** Ana, con idioma `en` y `numberFormat` `comma-dot`, pregunta su saldo y su tarjeta Visa tiene 4.342.000 COP de cupo disponible
- **THEN** la línea de esa cuenta es `Visa: 4,342,000 COP available`

#### Scenario: Movimientos recortados en inglés
- **WHEN** Ana, con idioma `en`, consulta un rango con 25 movimientos
- **THEN** el bot envía «From <desde> to <hasta>: 25 transactions.», los primeros 20 y «and 5 more.
  The full list is on the web.»

## REMOVED Requirements

### Requirement: Una vinculación rechazada no revela el motivo
**Reason**: Con el enlace, el bot ya sabe qué cuenta pide la vinculación, y el criterio de FIN-206 pide explicar cuando el número no es el de esa cuenta: el texto genérico queda solo para el celular sin admitir.
**Migration**: *Un número que no es el de la cuenta del enlace no vincula* y *Un celular sin admitir no vincula* describen los dos rechazos; un teléfono sin usuario ya no se busca, porque el usuario sale del enlace.
