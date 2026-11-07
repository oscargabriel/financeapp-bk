# telegram Specification

## Purpose

El bot de Telegram del lado del API: cómo entran los updates de Telegram, cómo se autentican y qué
recibe cada chat según esté vinculado o no a un usuario.

## Requirements

### Requirement: El webhook se autentica con el secreto de Telegram
`POST /api/telegram/webhook` SHALL aceptar solo peticiones cuya cabecera
`X-Telegram-Bot-Api-Secret-Token` sea igual al secreto configurado del webhook. Sin la cabecera, o
con otro valor, SHALL responder 401 con code `UNAUTHENTICATED` y field `authorization`, sin procesar
el update ni enviar nada al chat. El motivo del rechazo no SHALL salir en la respuesta.

#### Scenario: Update con el secreto correcto
- **WHEN** llega un update con la cabecera del secreto correcto
- **THEN** responde 200

#### Scenario: Sin la cabecera del secreto
- **WHEN** llega un update sin la cabecera `X-Telegram-Bot-Api-Secret-Token`
- **THEN** responde 401 con code `UNAUTHENTICATED` y field `authorization`
- **AND** no se envía ningún mensaje al chat

#### Scenario: Con un secreto equivocado
- **WHEN** llega un update con la cabecera y un valor distinto del secreto
- **THEN** responde 401 con code `UNAUTHENTICATED` y field `authorization`
- **AND** no se envía ningún mensaje al chat

### Requirement: Las credenciales de las otras cadenas no sirven en el webhook
El webhook SHALL rechazar con 401 una petición que traiga la Basic compartida o un Bearer válido en
lugar del secreto, y el secreto del webhook no SHALL autenticar ninguna otra ruta del API.

#### Scenario: Basic válida contra el webhook
- **WHEN** llega un update con la credencial Basic compartida y sin el secreto
- **THEN** responde 401 con code `UNAUTHENTICATED`

#### Scenario: Bearer válido contra el webhook
- **WHEN** llega un update con un access token válido y sin el secreto
- **THEN** responde 401 con code `UNAUTHENTICATED`

#### Scenario: El secreto contra otra ruta
- **WHEN** se pide `GET /api/status` o `GET /api/accounts` con la cabecera del secreto correcto y sin
  otra credencial
- **THEN** responde 401 con code `UNAUTHENTICATED`

### Requirement: Un chat sin vincular recibe una respuesta fija
Un mensaje de un chat privado que no está vinculado a un usuario, y que no trae un contacto, SHALL
recibir del bot, en ese mismo chat, el texto «Este chat todavía no está vinculado a una cuenta de
FinanceApp. Comparte tu número con el botón de abajo para vincularlo.», con un botón «Compartir mi
número» que pide el contacto propio. El mensaje no SHALL llegar al asistente ni al modelo.

#### Scenario: Mensaje de texto de un chat sin vincular
- **WHEN** llega, con el secreto correcto, un update con un mensaje de texto del chat privado 123456
  sin vincular
- **THEN** responde 200
- **AND** el bot envía al chat 123456 el texto fijo con el botón para compartir el contacto
- **AND** el asistente no recibe el mensaje

#### Scenario: Mensaje sin texto de un chat sin vincular
- **WHEN** llega, con el secreto correcto, un update con un mensaje sin texto ni contacto (una foto,
  un audio) del chat privado 123456 sin vincular
- **THEN** responde 200
- **AND** el bot envía al chat 123456 el texto fijo con el botón para compartir el contacto

### Requirement: Un update sin mensaje se ignora
Un update autenticado que no trae `message` ni `callback_query` (un mensaje editado, un cambio de
miembros) SHALL responder 200 sin enviar nada, para que Telegram no lo reintente.

#### Scenario: Update sin mensaje
- **WHEN** llega, con el secreto correcto, un update con `update_id` y sin `message` ni
  `callback_query`
- **THEN** responde 200
- **AND** no se envía ningún mensaje

#### Scenario: Mensaje editado
- **WHEN** llega, con el secreto correcto, un update con `update_id` y `edited_message`
- **THEN** responde 200
- **AND** no se envía ningún mensaje y el asistente no recibe nada

### Requirement: Cuerpo del update
Un update autenticado cuyo cuerpo no es JSON SHALL responder 400 con code `JSON_PARSING_ERROR` y
field `body`. El update SHALL traer `update_id`: sin él, 400 con code `VALIDATION_ERROR` y field
`updateId`. Si trae `message`, el mensaje SHALL traer `chat.id`: sin `chat`, 400 con code
`VALIDATION_ERROR` y field `message.chat`; con `chat` y sin `id`, el mismo error con field
`message.chat.id`. Si trae `callback_query`, SHALL traer su `id`: sin él, el mismo error con field
`callbackQuery.id`.

#### Scenario: Cuerpo que no es JSON
- **WHEN** llega, con el secreto correcto, un cuerpo que no es JSON
- **THEN** responde 400 con code `JSON_PARSING_ERROR` y field `body`

#### Scenario: Mensaje sin chat
- **WHEN** llega, con el secreto correcto, un update con `message` y sin `chat`
- **THEN** responde 400 con code `VALIDATION_ERROR` y field `message.chat`
- **AND** no se envía ningún mensaje

#### Scenario: Update sin update_id
- **WHEN** llega, con el secreto correcto, un update con un mensaje de texto y sin `update_id`
- **THEN** responde 400 con code `VALIDATION_ERROR` y field `updateId`
- **AND** no se envía ningún mensaje y el asistente no recibe nada

#### Scenario: Botón sin id
- **WHEN** llega, con el secreto correcto, un update con `callback_query` sin `id`
- **THEN** responde 400 con code `VALIDATION_ERROR` y field `callbackQuery.id`

### Requirement: Un fallo al responder no hace reintentar el update
Si Telegram no acepta el mensaje del bot o no responde, el webhook SHALL responder 200 igual y dejar
el fallo en el log con su status, para que Telegram no reenvíe el update.

#### Scenario: La Bot API rechaza el envío
- **WHEN** llega un mensaje autenticado de un chat sin vincular y la Bot API responde con error al
  enviar el texto fijo
- **THEN** el webhook responde 200

### Requirement: Credenciales del bot obligatorias y fuera de los logs
La aplicación SHALL leer el token del bot y el secreto del webhook de `TELEGRAM_BOT_TOKEN` y
`TELEGRAM_WEBHOOK_SECRET`, sin valor por defecto: sin ellas no arranca. El secreto SHALL tener entre
32 y 256 caracteres de `A-Z`, `a-z`, `0-9`, `_` y `-`, o la aplicación no arranca. Ni el token ni el
secreto SHALL aparecer en los logs, tampoco en los de un envío fallido.

#### Scenario: Sin las variables
- **WHEN** el servicio arranca sin `TELEGRAM_BOT_TOKEN` o sin `TELEGRAM_WEBHOOK_SECRET`
- **THEN** la aplicación no arranca

#### Scenario: Secreto que Telegram no aceptaría o demasiado corto
- **WHEN** el servicio arranca con un secreto de menos de 32 caracteres o con un carácter fuera del
  alfabeto admitido
- **THEN** la aplicación no arranca, y el error no incluye el valor del secreto

#### Scenario: Envío fallido
- **WHEN** la Bot API rechaza un envío
- **THEN** el log registra el fallo con su status y sin la URL que contiene el token

### Requirement: El bot solo atiende chats privados
Un mensaje de un chat que no es privado (un grupo, un supergrupo, un canal), o cuyo chat no dice su
tipo, SHALL recibir el texto «Este bot solo atiende chats privados.», sin botón, y no SHALL vincular
el chat aunque traiga un contacto, ni tratarlo como vinculado aunque lo esté.

#### Scenario: Mensaje de un grupo
- **WHEN** llega un update con un mensaje de texto de un chat de tipo `group`
- **THEN** responde 200
- **AND** el bot envía a ese chat el texto de solo chats privados

#### Scenario: Contacto propio compartido en un grupo
- **WHEN** llega un contacto propio, con un teléfono admitido de un usuario activo, desde un chat de
  tipo `supergroup`
- **THEN** responde 200
- **AND** el bot envía el texto de solo chats privados y el chat no queda vinculado

### Requirement: Vincular el chat con el contacto propio
Un chat privado sin vincular que comparte un contacto SHALL quedar vinculado al usuario cuando el
contacto es el propio del que escribe (su `user_id` es el `from.id` del mensaje), su teléfono, con
el `+` agregado si no lo trae, está en la lista de admitidos, es el `phone` de exactamente un
usuario activo y ese usuario tiene acceso total (plan efectivo `COURTESY` o `PAID`). El bot SHALL
responder «Hola, <nombre>. Este chat quedó vinculado a tu cuenta de FinanceApp.» y quitar el botón.

#### Scenario: Contacto propio con teléfono admitido
- **WHEN** el usuario activo Ana, en `COURTESY` y con `phone` `+573009990001` admitido, comparte su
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

### Requirement: Un contacto ajeno no vincula
Si el contacto compartido no es el propio del que escribe (no trae `user_id`, o es distinto del
`from.id` del mensaje, como en un contacto reenviado o uno de la agenda), el bot SHALL responder
«Solo puedo vincular este chat con tu propio número. Compártelo con el botón de abajo.», con el botón
para compartir el contacto, y no SHALL vincular el chat ni consultar la lista de admitidos.

#### Scenario: Contacto reenviado
- **WHEN** desde el chat privado 777001, con `from.id` 777001, llega un contacto con `user_id`
  888002 y el teléfono admitido de un usuario activo
- **THEN** responde 200
- **AND** el bot envía el texto de contacto ajeno con el botón y el chat no queda vinculado

#### Scenario: Contacto sin user_id
- **WHEN** llega un contacto sin `user_id` a un chat privado sin vincular
- **THEN** el bot envía el texto de contacto ajeno con el botón y el chat no queda vinculado

### Requirement: Una vinculación rechazada no revela el motivo
Si el contacto es el propio pero su teléfono no tiene formato E.164 tras agregarle el `+`, no está en
la lista de admitidos o no es el `phone` de ningún usuario activo, el bot SHALL responder «No pude
vincular este chat con ese número.», el mismo texto en todos los casos, y no SHALL vincular nada.

#### Scenario: Teléfono no admitido
- **WHEN** llega el contacto propio con el teléfono de un usuario activo que no está en la lista
- **THEN** responde 200
- **AND** el bot envía el texto genérico y el chat no queda vinculado

#### Scenario: Teléfono admitido sin usuario
- **WHEN** llega el contacto propio con un teléfono admitido que no es el `phone` de ningún usuario
- **THEN** el bot envía el mismo texto genérico y el chat no queda vinculado

#### Scenario: Teléfono de un usuario inactivo
- **WHEN** llega el contacto propio con el teléfono admitido de un usuario desactivado
- **THEN** el bot envía el mismo texto genérico y el chat no queda vinculado

### Requirement: Un chat vinculado depende de la lista de admitidos
En cada mensaje, un chat SHALL contar como vinculado solo si el usuario que lo tiene está activo y su
`phone` sigue en la lista de admitidos. Si no, el mensaje SHALL atenderse como el de un chat sin
vincular, desde ese mismo mensaje.

#### Scenario: El teléfono sale de la lista
- **WHEN** el chat 777001 está vinculado a Ana, se quita su teléfono de la lista y llega un mensaje
  de texto de ese chat
- **THEN** el bot envía el texto fijo de chat sin vincular con el botón
- **AND** el perfil de Ana trae `telegramLinked` `false`

#### Scenario: El usuario se desactiva
- **WHEN** el chat 777001 está vinculado a un usuario que se desactiva y llega un mensaje de ese chat
- **THEN** el bot envía el texto fijo de chat sin vincular con el botón

### Requirement: Un chat vinculado recibe un saludo fijo
Un chat privado vinculado que manda `/start`, con o sin parámetro, o que comparte un contacto,
propio o no, SHALL recibir «Hola, <nombre>. Este chat ya está vinculado a tu cuenta de FinanceApp.»,
sin botón. Ese mensaje no SHALL llegar al asistente ni cambiar la vinculación.

#### Scenario: Mensaje de texto de un chat vinculado
- **WHEN** llega el texto `/start` del chat 777001, vinculado a Ana
- **THEN** responde 200
- **AND** el bot envía «Hola, Ana. Este chat ya está vinculado a tu cuenta de FinanceApp.»
- **AND** el asistente no recibe el mensaje

#### Scenario: Contacto de otro usuario en un chat vinculado
- **WHEN** desde el chat 777001, vinculado a Ana, se comparte el contacto propio con el teléfono
  admitido de otro usuario activo
- **THEN** el bot envía el saludo de chat vinculado a Ana y el chat sigue vinculado a Ana

### Requirement: Los teléfonos no aparecen en los logs
Ni el teléfono del contacto ni el `phone` del usuario SHALL aparecer en los logs de la aplicación,
tampoco cuando la vinculación falla o la base no responde.

#### Scenario: Vinculación fallida
- **WHEN** llega el contacto propio con un teléfono no admitido
- **THEN** ningún log de la petición contiene el teléfono

#### Scenario: Vinculación exitosa
- **WHEN** un chat se vincula con un teléfono admitido
- **THEN** ningún log de la petición contiene el teléfono

### Requirement: El chat vinculado habla con el asistente
Un texto, una nota de voz, un audio o una foto, con o sin pie, de un chat privado vinculado SHALL
llegar al asistente como el usuario del chat y por el canal de Telegram: el texto o el pie como texto,
y la nota de voz, el audio o la foto en su tamaño más grande como archivo. Lo que registre SHALL quedar
con `origin` `TELEGRAM`. El archivo no SHALL guardarse.

#### Scenario: Texto que registra un gasto
- **WHEN** Ana, vinculada al chat 777001, escribe un mensaje que el asistente interpreta como un gasto
  en su cuenta Billetera
- **THEN** responde 200
- **AND** el gasto queda pendiente para Ana con `origin` `TELEGRAM`, y aparece en
  `GET /api/transactions/pending`

#### Scenario: Foto con pie
- **WHEN** Ana manda una foto de un recibo con un pie de foto
- **THEN** el asistente recibe el pie como texto y la foto más grande que mandó Telegram como imagen
  `image/jpeg`

#### Scenario: Nota de voz sin texto
- **WHEN** Ana manda una nota de voz sin pie
- **THEN** el asistente recibe solo el audio `audio/ogg`, sin texto

#### Scenario: Mensaje de un chat sin vincular
- **WHEN** llega un texto o una foto del chat privado 123456, sin vincular
- **THEN** el asistente no recibe nada y el bot envía el texto fijo de chat sin vincular

### Requirement: Lo registrado se muestra con Confirmar y Descartar
Cuando el asistente registra, el bot SHALL enviar cada movimiento con el número que le dio el
asistente, su tipo, cuenta (y cuenta destino en una transferencia), categoría, monto con moneda, la
línea «Cuotas: N» si tiene más de una, descripción y fecha en la zona del usuario, seguido de «Si no
los confirmas aquí, quedan en Pendientes de la web.», con dos botones, «Confirmar» y «Descartar»,
que actúan sobre todo el grupo.

#### Scenario: Un gasto registrado
- **WHEN** el asistente registra un gasto de 45000 COP en Billetera, categoría Mercado, descripción
  «Almuerzo», hoy
- **THEN** el bot envía «Registré 1 movimiento sin confirmar:» y el gasto con esos datos, la fecha de
  hoy como `dd/mm/aaaa` y el monto como `45.000 COP`
- **AND** el mensaje lleva los botones Confirmar y Descartar del grupo

#### Scenario: Dos movimientos en un mensaje
- **WHEN** el asistente registra dos gastos de un mismo mensaje
- **THEN** el bot envía «Registré 2 movimientos sin confirmar:», los dos numerados con el número que
  les dio el asistente, y un solo par de botones para los dos

#### Scenario: Lo que no se confirma en el chat
- **WHEN** el asistente registra un gasto y Ana no toca ningún botón
- **THEN** el gasto sigue en `GET /api/transactions/pending` y se puede confirmar desde la web

#### Scenario: Un gasto a 3 cuotas
- **WHEN** el asistente registra un gasto de 300000 COP en la Mastercard con 3 cuotas y otro sin
  cuotas
- **THEN** el primero lleva la línea «Cuotas: 3» después del monto, y el segundo no lleva línea de
  cuotas

#### Scenario: Las cuotas en inglés
- **WHEN** el usuario vinculado tiene el idioma `en` y el asistente registra un gasto con 3 cuotas
- **THEN** el gasto lleva la línea «Installments: 3»

### Requirement: Confirmar el grupo desde el chat
Al tocar «Confirmar», el bot SHALL confirmar todo lo que siga pendiente de ese grupo para el usuario
del chat, quitar los botones del mensaje y responder «Listo, guardé N movimiento(s).». Si confirmar
falla por otra causa que no sea que el grupo ya no está pendiente, SHALL responder «No pude guardar
los movimientos ahora. Intenta de nuevo o revísalos en Pendientes de la web.» y dejar los botones.

#### Scenario: Confirmar un grupo pendiente
- **WHEN** Ana toca Confirmar en el mensaje de un grupo con un gasto pendiente
- **THEN** responde 200
- **AND** el gasto queda `CONFIRMED`, ya no aparece en los pendientes y mueve el saldo de su cuenta
- **AND** el bot quita los botones y envía «Listo, guardé 1 movimiento.»

#### Scenario: Una regla de la confirmación falla
- **WHEN** Ana toca Confirmar y la confirmación del grupo falla por una regla del alta (la cuenta se
  archivó)
- **THEN** el grupo sigue pendiente, el bot envía el texto de no pude guardar y los botones quedan

### Requirement: Descartar el grupo desde el chat
Al tocar «Descartar», el bot SHALL descartar todo lo que siga pendiente de ese grupo para el usuario
del chat, quitar los botones y responder «Descarté los movimientos. No se guardó nada.».

#### Scenario: Descartar un grupo pendiente
- **WHEN** Ana toca Descartar en el mensaje de un grupo con dos gastos pendientes
- **THEN** responde 200
- **AND** los dos gastos dejan de existir y no aparecen en los pendientes
- **AND** el bot quita los botones y envía el texto de descartados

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

### Requirement: Aclaraciones y lo que el asistente no hace
Cuando el asistente pide una aclaración o responde que no puede hacer lo pedido, el bot SHALL enviar
el `message` del asistente tal cual, sin botones.

#### Scenario: Cuenta que no existe
- **WHEN** Ana pide registrar un gasto en una cuenta que no tiene
- **THEN** el bot envía la aclaración del asistente y no se crea ningún movimiento

#### Scenario: Mensaje que no es una función
- **WHEN** Ana escribe algo que el asistente no interpreta como registrar ni consultar
- **THEN** el bot envía el `message` de no soportado del asistente

### Requirement: Consultar el saldo desde el chat
Cuando el asistente responde un saldo, el bot SHALL enviar el rango, los ingresos, los gastos, el neto
del periodo y el neto desde siempre en la moneda del usuario, y cada cuenta con su nombre, su saldo y
su moneda. Una cuenta con cupo disponible SHALL mostrar ese cupo, seguido de la palabra «disponible»,
en lugar de su saldo.

#### Scenario: Saldo del mes
- **WHEN** Ana pide su saldo
- **THEN** el bot envía los totales del mes en curso y una línea por cuenta, como `Billetera: 120.000 COP`

#### Scenario: Tarjeta con cupo
- **WHEN** Ana pide su saldo y su tarjeta Visa tiene 4.342.000 COP de cupo disponible
- **THEN** la línea de esa cuenta es `Visa: 4.342.000 COP disponible`

#### Scenario: Tarjeta con el cupo en cero
- **WHEN** Ana pide su saldo y su tarjeta Visa tiene 0 COP de cupo disponible
- **THEN** la línea de esa cuenta es `Visa: 0 COP disponible`

#### Scenario: Tarjeta sin cupo cargado
- **WHEN** Ana pide su saldo y su tarjeta no tiene cupo cargado
- **THEN** la línea de esa cuenta muestra su saldo, sin la palabra «disponible»

### Requirement: Consultar movimientos desde el chat
Cuando el asistente responde una consulta de movimientos, el bot SHALL enviar el rango, cuántos son y
los totales, y una línea por movimiento con su fecha, tipo, monto con moneda, descripción, cuenta y
categoría, hasta 20. Si hay más, SHALL terminar con «y N más. La lista completa está en la web.».

#### Scenario: Pocos movimientos
- **WHEN** Ana pide sus gastos de la semana y son 3
- **THEN** el bot envía el resumen y las 3 líneas

#### Scenario: Más de 20
- **WHEN** la consulta devuelve 25 movimientos
- **THEN** el bot envía 20 líneas y «y 5 más. La lista completa está en la web.»

### Requirement: Ningún mensaje del bot pasa del límite de Telegram
Ningún mensaje del bot SHALL pasar de 4096 caracteres. Si una lista de movimientos, registrados o
consultados, no cabe, el bot SHALL mostrar los primeros que quepan y decir cuántos faltan; los botones
de un registro siguen actuando sobre todo el grupo.

#### Scenario: Registro largo
- **WHEN** el asistente registra 40 movimientos con descripciones de 255 caracteres
- **THEN** el bot envía un mensaje de hasta 4096 caracteres con los primeros, cuántos faltan, y los
  botones del grupo

### Requirement: Contenido que el bot no acepta
Un mensaje de un chat vinculado que no trae texto, nota de voz, audio, foto ni contacto (un video, un
documento, un sticker, una ubicación) SHALL recibir «Solo entiendo texto, notas de voz, audios y
fotos.», sin llamar al asistente.

#### Scenario: Video
- **WHEN** Ana manda un video
- **THEN** responde 200, el bot envía el texto de contenido no aceptado y el asistente no recibe nada

#### Scenario: Documento
- **WHEN** Ana manda un PDF como documento
- **THEN** el bot envía el texto de contenido no aceptado y el asistente no recibe nada

### Requirement: Archivo que el asistente no acepta
Una nota de voz, un audio o una foto de más de 5 MB, o cuyo contenido no es de un tipo que el
asistente admite, SHALL recibir «No pude leer ese archivo. Manda una foto o una nota de voz de hasta
5 MB.», sin llamar al modelo. Si Telegram declara un tamaño mayor, el bot no SHALL descargarlo.

#### Scenario: Nota de voz demasiado grande
- **WHEN** Ana manda una nota de voz con `file_size` de 6 MB
- **THEN** el bot envía el texto de archivo no admitido sin descargar el archivo

#### Scenario: Audio de un tipo no admitido
- **WHEN** Ana manda un audio cuyo contenido no es de un formato de audio admitido
- **THEN** el bot envía el texto de archivo no admitido y el modelo no recibe nada

### Requirement: Un fallo del asistente pide reintentar
Si el modelo falla o no responde, si Telegram no entrega el archivo, o si no se puede leer el chat o
registrar el update, el bot SHALL enviar «No pude procesar tu mensaje. Intenta de nuevo en un
momento.» y el webhook SHALL responder 200, sin crear nada. El texto del usuario no SHALL ir al log.

#### Scenario: El modelo falla
- **WHEN** Ana manda un texto y el modelo responde con error
- **THEN** responde 200, no se crea ningún movimiento y el bot envía el texto de reintentar

#### Scenario: Telegram no entrega el archivo
- **WHEN** Ana manda una foto y la Bot API falla al dar el archivo
- **THEN** responde 200 y el bot envía el texto de reintentar

### Requirement: Un update repetido no se procesa dos veces
Un update cuyo `update_id` ya se atendió en los dos últimos días SHALL responder 200 sin enviar nada
ni llamar al asistente, también si es un botón.

#### Scenario: El mismo mensaje dos veces
- **WHEN** llega dos veces el mismo update con un texto que registra un gasto
- **THEN** las dos respuestas son 200
- **AND** solo se crea un gasto y el bot envía un solo mensaje

#### Scenario: El mismo botón dos veces
- **WHEN** llega dos veces el mismo update de Confirmar
- **THEN** el grupo se confirma una vez y el bot responde una sola vez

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

### Requirement: Un aviso fallido no deshace la desvinculación
Si Telegram no acepta el aviso o no responde dentro de su tiempo de espera, la desvinculación SHALL
quedar hecha y la respuesta del endpoint que la pidió MUST NOT cambiar. El fallo SHALL quedar en el
log sin el token del bot.

#### Scenario: La Bot API rechaza el aviso
- **WHEN** un usuario con el chat vinculado pide `DELETE /api/users/me/telegram` y la Bot API responde con error al enviar el aviso
- **THEN** la respuesta es 200 con `telegramLinked` `false`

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

### Requirement: Los textos fijos del bot salen en el idioma del usuario vinculado
Todo lo que el bot envía a un chat privado vinculado SHALL salir en el idioma guardado de su usuario
(`es` o `en`), leído en cada update: el saludo, la confirmación de `/desvincular` y su cancelado, el
registro con sus rótulos y nombres de tipo, el saldo, los movimientos, lo guardado o descartado con
los botones, el contenido o archivo no admitido y los textos de reintentar y de no guardado. Los
textos de los botones SHALL salir en el mismo idioma. Los montos SHALL ir seguidos del código de la
moneda y, como las fechas, en los formatos de *Las fechas y los montos del bot siguen los formatos del
usuario vinculado*. Los nombres de cuentas y categorías y la descripción de un
movimiento MUST NOT traducirse. Los textos en español son los que fija el resto de esta spec; los
ingleses, los de *Los textos del bot en inglés*.

#### Scenario: Saludo a un usuario en inglés
- **WHEN** llega el texto `/start` del chat 777001, vinculado a Ana, con idioma `en`
- **THEN** el bot envía «Hi, Ana. This chat is already linked to your FinanceApp account.»

#### Scenario: Registro de un usuario en inglés
- **WHEN** el asistente registra para Ana, con idioma `en`, `dateFormat` `dmy` y `numberFormat`
  `comma-dot`, un gasto de 45000.5 COP en Billetera, categoría Mercado, descripción «Almuerzo», hoy
- **THEN** el bot envía «I registered 1 unconfirmed transaction:», el gasto como «1. Expense» con
  «Account: Billetera», «Category: Mercado», «Amount: 45,000.5 COP», «Description: Almuerzo» y
  «Date: » con la fecha de hoy como `dd/mm/aaaa`, y «If you do not confirm them here, they stay in
  Pending on the web.»
- **AND** el mensaje lleva los botones «Confirm» y «Discard» del grupo

#### Scenario: Confirmar en inglés
- **WHEN** Ana, con idioma `en`, toca Confirm en un grupo de dos movimientos pendientes
- **THEN** el bot envía «Done, I saved 2 transactions.»

#### Scenario: /desvincular en inglés
- **WHEN** llega el texto `/desvincular` del chat de Ana, con idioma `en`
- **THEN** el bot envía la confirmación en inglés con los botones «Unlink» y «Cancel»

#### Scenario: Un fallo del asistente en inglés
- **WHEN** Ana, con idioma `en`, escribe un texto y el asistente falla
- **THEN** el bot envía «I could not process your message. Try again in a moment.»

#### Scenario: Usuario en español
- **WHEN** el asistente registra para Ana, con idioma `es` y `numberFormat` `dot-comma`, el mismo gasto
- **THEN** el bot envía «Registré 1 movimiento sin confirmar:» con «Monto: 45.000,5 COP» y los
  botones «Confirmar» y «Descartar»

#### Scenario: Cambio de idioma desde el perfil
- **WHEN** Ana, con idioma `es`, cambia su idioma a `en` con `PATCH /api/users/me/preferences` y después
  manda `/start` desde su chat
- **THEN** el bot envía el saludo en inglés

### Requirement: Las fechas y los montos del bot siguen los formatos del usuario vinculado
El bot SHALL escribir las fechas y los rangos en el `dateFormat` guardado del usuario vinculado y sus
montos en su `numberFormat`, leídos en cada update y sin importar su idioma. Con `dmy-text`, el mes
SHALL salir en el idioma del usuario y sin punto. Los escenarios de esta spec que no nombran un formato
suponen `dmy`, con `dot-comma` en español y `comma-dot` en inglés.

#### Scenario: Saldo con mdy y comma-dot en español
- **WHEN** Ana, con idioma `es`, `dateFormat` `mdy` y `numberFormat` `comma-dot`, pregunta su saldo del
  01/10/2026 al 31/10/2026 y tiene 45000.5 COP de ingresos
- **THEN** el bot envía «Del 10/01/2026 al 10/31/2026:» y «Ingresos: 45,000.5 COP»

#### Scenario: Registro con iso
- **WHEN** el asistente registra para Ana, con `dateFormat` `iso`, un gasto del 2 de noviembre de 2026
- **THEN** el rótulo de la fecha del gasto la muestra como `2026-11-02`

#### Scenario: Lista de movimientos con dmy-text en español
- **WHEN** Ana, con idioma `es` y `dateFormat` `dmy-text`, consulta sus movimientos del 02/11/2026 al
  03/11/2026
- **THEN** el rango y cada línea muestran la fecha como `02/nov/2026`

#### Scenario: Mes en texto en inglés
- **WHEN** Ana, con idioma `en` y `dateFormat` `dmy-text`, consulta sus movimientos del 02/11/2026 al
  03/11/2026
- **THEN** el rango y cada línea muestran la fecha como `02/Nov/2026`

#### Scenario: Inglés con dot-comma
- **WHEN** Ana, con idioma `en` y `numberFormat` `dot-comma`, pregunta su saldo y tiene 45000.5 COP de
  ingresos
- **THEN** el bot envía «Income: 45.000,5 COP»

#### Scenario: Cambiar el formato vale desde el mensaje siguiente
- **WHEN** Ana cambia su `dateFormat` con `PATCH /api/users/me/preferences` y después pregunta su saldo
  desde su chat
- **THEN** el bot envía el rango con el formato nuevo

### Requirement: Un chat sin vincular usa dmy y el separador de su idioma
Sin un usuario vinculado, los textos del bot SHALL usar `dmy` y el separador del idioma de Telegram:
`dot-comma` en español y `comma-dot` en inglés. Hoy ningún texto de un chat sin vincular lleva fecha ni
monto; esta regla SHALL regir cualquiera que los lleve.

#### Scenario: Formatos de un chat sin vincular en inglés
- **WHEN** los textos del bot se arman sin usuario, con idioma de Telegram `en-US`, para un monto de
  45000.5 COP y la fecha 02/11/2026
- **THEN** salen como `45,000.5 COP` y `02/11/2026`

#### Scenario: Formatos de un chat sin vincular en otro idioma
- **WHEN** los textos del bot se arman sin usuario, con idioma de Telegram `pt-BR`, para un monto de
  45000.5 COP y la fecha 02/11/2026
- **THEN** salen como `45.000,5 COP` y `02/11/2026`

### Requirement: Un chat sin vincular responde en el idioma de Telegram
Un update de un chat privado sin vincular, o de un chat no privado, SHALL recibir sus textos fijos
—chat sin vincular, contacto ajeno, vinculación rechazada, solo chats privados, reintentar— en inglés
si el `from.language_code` del mensaje o del botón empieza por `en`, y en español con cualquier otro
valor o sin él. El texto del botón «Compartir mi número» SHALL salir en el mismo idioma. Al vincular,
el saludo de chat recién vinculado y el rechazo a un usuario gratis SHALL salir en el idioma guardado
del usuario del teléfono, no en el de Telegram.

#### Scenario: Chat sin vincular en inglés
- **WHEN** llega un texto del chat privado 123456, sin vincular, con `from.language_code` `en-US`
- **THEN** el bot envía «This chat is not linked to a FinanceApp account yet. Share your number with
  the button below to link it.» con el botón «Share my number»

#### Scenario: Código que no es inglés
- **WHEN** llega un texto del chat privado 123456, sin vincular, con `from.language_code` `pt-BR`
- **THEN** el bot envía el texto fijo de chat sin vincular en español, con el botón «Compartir mi
  número»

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

#### Scenario: Vincular a un usuario en inglés desde un Telegram en español
- **WHEN** el chat privado 123456, con `from.language_code` `es`, comparte el contacto propio con el
  teléfono admitido de Ana, con idioma `en` y acceso total
- **THEN** el chat queda vinculado y el bot envía «Hi, Ana. This chat is now linked to your
  FinanceApp account.»

#### Scenario: Usuario gratis en inglés
- **WHEN** el chat privado 123456, con `from.language_code` `es`, comparte el contacto propio con el
  teléfono admitido de Bea, gratis y con idioma `en`
- **THEN** el chat no se vincula y el bot envía «Telegram requires full access.»

### Requirement: El aviso de desvinculación sale en el idioma del usuario
El aviso de *El chat recibe un aviso al desvincularse* SHALL salir en el idioma del usuario que
tenía el chat: el que queda guardado tras la operación que lo desvinculó, sea
`DELETE /api/users/me/telegram`, un `PATCH /api/users/me` que cambia o borra el `phone` o el botón
Desvincular del bot.

#### Scenario: Desvinculado desde el perfil en inglés
- **WHEN** Ana, con idioma `en`, pide `DELETE /api/users/me/telegram`
- **THEN** el bot envía a su chat «This chat was unlinked from your FinanceApp account. To link it
  again, write to me and share your number.»

#### Scenario: Cambio de celular de un usuario en inglés
- **WHEN** Ana, con idioma `en`, pide `PATCH /api/users/me` con otro `phone`
- **THEN** el bot envía a su chat el aviso en inglés

#### Scenario: Cambio de celular e idioma en el mismo PATCH
- **WHEN** Ana, con idioma `es`, pide `PATCH /api/users/me` con otro `phone` y `language` `en`
- **THEN** el bot envía a su chat el aviso en español: el parche del perfil no cambia el idioma

#### Scenario: Desvinculado desde el bot en inglés
- **WHEN** Ana, con idioma `en`, toca Unlink tras `/desvincular`
- **THEN** el bot envía a su chat el aviso en inglés

### Requirement: Los textos del bot en inglés
En inglés, el bot SHALL enviar estos textos en lugar de los españoles de esta spec:

| Español | Inglés |
|---|---|
| Este bot solo atiende chats privados. | This bot only works in private chats. |
| Este chat todavía no está vinculado a una cuenta de FinanceApp. Comparte tu número con el botón de abajo para vincularlo. | This chat is not linked to a FinanceApp account yet. Share your number with the button below to link it. |
| Solo puedo vincular este chat con tu propio número. Compártelo con el botón de abajo. | I can only link this chat with your own number. Share it with the button below. |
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
| ¿Quieres desvincular este chat de tu cuenta de FinanceApp? Para volver a vincularlo tendrás que compartir tu número otra vez. | Do you want to unlink this chat from your FinanceApp account? To link it again you will have to share your number again. |
| Listo, este chat sigue vinculado a tu cuenta de FinanceApp. | Done, this chat is still linked to your FinanceApp account. |
| Este chat se desvinculó de tu cuenta de FinanceApp. Para volver a vincularlo, escríbeme y comparte tu número. | This chat was unlinked from your FinanceApp account. To link it again, write to me and share your number. |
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

### Requirement: El update admite el idioma de Telegram
El webhook SHALL leer `message.from.language_code` y `callback_query.from.language_code`, sin
exigirlos ni validar su formato: un update sin ellos, o con un valor cualquiera, SHALL atenderse
igual que hoy y responder 200.

#### Scenario: Update con language_code
- **WHEN** llega, con el secreto correcto, un update con un mensaje de texto y
  `message.from.language_code` `en`
- **THEN** responde 200

#### Scenario: Botón con language_code
- **WHEN** llega, con el secreto correcto, un update con `callback_query` que trae `id`, `data` y
  `from.language_code` `en`
- **THEN** responde 200

### Requirement: Una corrección se muestra con lo que sigue pendiente
Cuando el asistente corrige, confirma o descarta pendientes del grupo, el bot SHALL enviar el `message`
del asistente y cada movimiento que sigue pendiente en el formato del registro, con el número que le dio
el asistente, y cerrar con «Si no los confirmas aquí, quedan en Pendientes de la web.», con los botones
Confirmar y Descartar del grupo. Si no queda ninguno pendiente, SHALL enviar solo el `message`, sin
botones.

#### Scenario: Corregir la categoría del 1
- **WHEN** Ana tiene un grupo de dos gastos registrado por el bot y escribe «el 1 en Mercado»
- **THEN** el bot envía el `message` de la corrección, los dos gastos numerados 1 y 2 con el 1 en Mercado, y los botones Confirmar y Descartar del grupo

#### Scenario: Lo corregido queda pendiente
- **WHEN** Ana corrige por el bot el monto del 1 a 50000
- **THEN** `GET /api/transactions/pending` trae ese gasto con `amount` 50000 y origen `TELEGRAM`

#### Scenario: Uno ya confirmado no se renumera
- **WHEN** del grupo de dos se confirmó el 1 desde la web y Ana corrige el 2
- **THEN** el bot muestra solo el 2, con el número 2

#### Scenario: Los botones del registro tras corregir
- **WHEN** tras corregir el 1 Ana toca Confirmar en el mensaje del registro
- **THEN** se confirma lo que sigue pendiente del grupo, con la corrección aplicada

#### Scenario: Una corrección que no se puede aplicar
- **WHEN** Ana escribe «el 1 en Joyas» y no tiene esa categoría
- **THEN** el bot envía la aclaración del asistente sin botones y nada cambia

#### Scenario: Confirmar una parte
- **WHEN** Ana tiene un grupo de dos gastos registrado por el bot y escribe «confirma el 1»
- **THEN** el bot envía el `message` del asistente y solo el gasto 2, con el número 2, y los botones Confirmar y Descartar del grupo; `GET /api/transactions/pending` ya no trae el 1

#### Scenario: Los botones del registro tras confirmar una parte
- **WHEN** tras confirmar el 1 por texto Ana toca Confirmar en el mensaje del registro
- **THEN** se confirma el 2, lo único que sigue pendiente del grupo

#### Scenario: Ya no queda nada pendiente
- **WHEN** Ana escribe «confirma todos» y los dos se aprueban
- **THEN** el bot envía solo el `message` del asistente, sin movimientos ni botones
