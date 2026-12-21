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

### Requirement: Aviso al agotar el cupo del asistente

El bot SHALL aplicar al mensaje de un chat vinculado el cupo del usuario que comparte con la web. Si se agota, el bot informa en el idioma del perfil que se alcanzó el límite y cuántos segundos faltan para reintentar. El webhook responde 200.

#### Scenario: Queda cupo tras usar el chat web

- **WHEN** un usuario habilitado manda un mensaje válido al bot con un cupo restante en ambas ventanas
- **THEN** el webhook devuelve 200, se procesa el mensaje y la siguiente petición web del mismo usuario encuentra el cupo consumido

#### Scenario: El usuario vinculado ya consumió su cupo

- **WHEN** llega un mensaje válido del usuario con cualquiera de las dos ventanas llena
- **THEN** el webhook responde 200 y el bot envía al chat la espera en segundos en español o inglés según el perfil
- **AND** no se llama al modelo ni se generan pendientes

#### Scenario: Un update inválido conserva el error del webhook

- **WHEN** el webhook recibe un cuerpo malformado o un update sin `update_id`
- **THEN** responde 400 con `JSON_PARSING_ERROR` en `body` o `VALIDATION_ERROR` en `updateId`, respectivamente, sin consumir cupo

#### Scenario: El webhook requiere su secreto

- **WHEN** el update llega sin el secreto correcto, incluso si lleva Basic o Bearer
- **THEN** se recibe 401 `UNAUTHENTICATED` en `authorization` y el usuario conserva su cupo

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

### Requirement: Límite de tasa en memoria para chats no vinculados
Un chat de Telegram no vinculado SHALL quedar limitado a 5 mensajes por minuto por `chatId` en un
mapa en memoria acotado a 1000 entradas. Al superar el límite, el webhook SHALL responder 200 sin
consultar la base de datos ni contestar por la Bot API. Un chat vinculado no SHALL verse afectado
por este límite.

#### Scenario: Sexto mensaje de un chat no vinculado dentro del mismo minuto
- **WHEN** un chat privado no vinculado envía 5 mensajes en menos de un minuto y llega un sexto
  update de ese mismo `chatId` dentro de la misma ventana
- **THEN** el webhook responde 200
- **AND** no consulta la base de datos ni envía respuesta por la Bot API

#### Scenario: Ventana de un minuto vencida
- **WHEN** un chat no vinculado alcanzó el límite de 5 mensajes y transcurre más de un minuto desde
  el primer mensaje de la ventana
- **THEN** un nuevo mensaje de ese chat vuelve a atenderse con normalidad

#### Scenario: Chat vinculado sin límite de no vinculados
- **WHEN** un chat vinculado a un usuario activo envía más de 5 mensajes en menos de un minuto
- **THEN** este límite no lo bloquea y sus mensajes continúan el flujo de chat vinculado

#### Scenario: Mapa acotado a 1000 chats no vinculados
- **WHEN** más de 1000 chats no vinculados distintos envían mensajes
- **THEN** el mapa en memoria conserva como máximo 1000 entradas desalojando primero las vencidas y,
  si siguen llenas, la entrada más antigua

### Requirement: Archivos sin file_id válido se ignoran sin fallar
Un update de Telegram cuya foto, nota de voz o audio llegue con `file_id` nulo o en blanco (o un
elemento nulo en `photo`) SHALL ignorar ese archivo en lugar de lanzar un error o intentar
descargarlo. Si `photo` contiene varios tamaños, SHALL tomar el último con `file_id` no vacío.

#### Scenario: Foto con file_id nulo
- **WHEN** llega un update con `photo` cuyos elementos tienen `file_id` nulo o en blanco y sin texto
- **THEN** el mensaje se procesa sin archivo y sin lanzar `NullPointerException`
- **AND** el webhook responde 200

#### Scenario: Foto con último tamaño sin file_id y tamaño anterior válido
- **WHEN** llega un update con `photo` donde el primer tamaño tiene `file_id` válido y el último
  tiene `file_id` nulo o en blanco
- **THEN** se selecciona la foto con `file_id` válido

#### Scenario: Nota de voz o audio con file_id nulo o en blanco
- **WHEN** llega un update con `voice` o `audio` cuyo `file_id` es nulo o en blanco
- **THEN** el mensaje se procesa sin archivo y sin lanzar `NullPointerException`
