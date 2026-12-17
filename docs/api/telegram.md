# Contrato del API — Telegram

Parte del [contrato del API](contrato-api.md). Lo común a todos los endpoints —URL base, formato,
autenticación y errores— está en [generalidades.md](generalidades.md).

Este endpoint no es para el front: lo llama Telegram, que entrega por webhook los mensajes que
recibe el bot. Se documenta para quien registre el webhook o pruebe el bot.

### `POST /api/telegram/webhook`

Recibe un [update](https://core.telegram.org/bots/api#update) de la Bot API (FIN-89). **Secreto del
webhook**: Telegram repite en cada update, en la cabecera `X-Telegram-Bot-Api-Secret-Token`, el
`secret_token` con el que se registró el webhook. Ni la Basic ni el Bearer sirven aquí, y el secreto
no sirve en ninguna otra ruta (ver [generalidades.md](generalidades.md#secreto-del-webhook--telegramwebhook)).

```
X-Telegram-Bot-Api-Secret-Token: <secreto>
```

Del update solo se leen estos campos; el resto se ignora.

| Campo | Obligatorio | Formato |
|---|---|---|
| `update_id` | sí | Entero. Telegram siempre lo manda; sin él no hay cómo saber si el update ya se atendió (FIN-61) |
| `message` | no | Objeto. Sin él ni `callback_query` (un mensaje editado, un cambio de miembros) el update se acepta y no se responde nada |
| `message.chat.id` | sí, si llega `message` | Entero: el chat al que responde el bot |
| `message.chat.type` | no | Texto. Solo `private` se atiende; cualquier otro, o ninguno, es un chat no privado (FIN-60) |
| `message.from.id` | no | Entero: quien escribe. Sin él, ningún contacto cuenta como propio |
| `message.from.language_code` | no | Texto: el idioma de la interfaz de Telegram de quien escribe (`en`, `en-US`, `pt-BR`…). Sin validar; ver *Idioma de las respuestas* (FIN-201) |
| `message.contact.phone_number` | no | Texto. Telegram lo manda con o sin `+`; el bot se lo agrega si falta |
| `message.contact.user_id` | no | Entero: de quién es el contacto. Solo vincula si es el `from.id` |
| `message.text`, `message.caption` | no | Texto. El pie de una foto, nota de voz o audio cuenta como su texto (FIN-61). `/start <token>` abre el enlace del perfil (FIN-206) |
| `message.photo[].file_id`, `.file_size` | no | La foto. Se toma el último tamaño, el más grande, como `image/jpeg` |
| `message.voice.file_id`, `.file_size`, `.mime_type` | no | La nota de voz. Sin `mime_type`, `audio/ogg` |
| `message.audio.file_id`, `.file_size`, `.mime_type` | no | El audio |
| `callback_query` | no | Objeto: el toque de un botón Confirmar o Descartar (FIN-61), o Desvincular o Cancelar (FIN-149) |
| `callback_query.id` | sí, si llega `callback_query` | Texto: con él se cierra la espera del botón |
| `callback_query.message.message_id`, `.chat.id`, `.chat.type` | no | El mensaje del botón y su chat. Sin ellos el botón no hace nada más que cerrar la espera |
| `callback_query.from.language_code` | no | Texto: igual que `message.from.language_code`, de quien toca el botón. Sin validar |
| `callback_query.data` | no | Texto: `confirmar:<groupId>`, `descartar:<groupId>`, `desvincular:confirmar` o `desvincular:cancelar` |

**200 OK**, sin cuerpo. El bot contesta en el mismo chat con `sendMessage` de la Bot API, no en el
cuerpo de la respuesta, en texto plano y sin pasar de 4096 caracteres.

**Idioma de las respuestas** (FIN-201). El bot responde en español o en inglés. Con un usuario
vinculado, en el `language` de su perfil, que se lee en cada update: cambiarlo desde
[`PATCH /api/users/me/preferences`](usuarios.md#patch-apiusersmepreferences) vale desde el mensaje siguiente. Si no hay usuario (chat sin
vincular o no privado), en el de `from.language_code`: `en` si empieza por `en`, sin distinguir
mayúsculas, y español con cualquier otro valor o sin él. Con un enlace abierto (FIN-206), todo lo
que responde el bot hasta vincular, y el botón, sale en el `language` del usuario del enlace, no en
el de Telegram. El aviso de desvinculación sale en el idioma del perfil guardado.

**Formato de fechas y montos** (FIN-236). Con un usuario vinculado, los montos y las fechas siguen su
`numberFormat` y su `dateFormat`, no su idioma, y se leen en cada update: cambiarlos desde
[`PATCH /api/users/me/preferences`](usuarios.md#patch-apiusersmepreferences) vale desde el mensaje siguiente. Un monto sale como `45.000,5 COP`
(`dot-comma`) o `45,000.5 COP` (`comma-dot`), y una fecha como `02/11/2026` (`dmy`), `11/02/2026`
(`mdy`), `2026-11-02` (`iso`) o `02/nov/2026` (`dmy-text`, con el mes en el idioma del usuario y sin
punto). Sin usuario, `dmy` y el separador del idioma de Telegram: `dot-comma` salvo en `en`. Las
tablas de abajo muestran los textos en español; los ingleses están en
[Textos en inglés](#textos-en-inglés).

**Un update se atiende como mucho una vez** (FIN-61). Antes de nada se anota su `update_id` en
`finance.telegram_updates`, que guarda los de los dos últimos días: un update repetido, también un
botón, responde 200 sin contestar nada ni llamar al asistente. Se anota antes de procesar, así que
si algo falla a mitad el usuario vuelve a mandar el mensaje.

**Vincular el chat** (FIN-60, FIN-206). El chat se vincula a la cuenta que pidió el enlace, no a
quien tenga el número. Son tres pasos:

1. El usuario pide el enlace con [`POST /api/users/me/telegram/link`](usuarios.md#post-apiusersmetelegramlink)
   y lo abre en Telegram: el bot recibe `/start <token>`.
2. Con un token vigente, el bot asocia el pedido a ese chat y responde con el botón «Compartir mi
   número» (`request_contact`), que manda el contacto propio del que lo toca.
3. Con el contacto propio, el chat queda vinculado a la cuenta del enlace si el teléfono es el
   `phone` de esa cuenta, está en la lista de admitidos, la cuenta sigue activa y tiene acceso total
   (FIN-171: `COURTESY` o `PAID`; si es gratis no se vincula). El pedido se borra.

Sin enlace abierto, un contacto no vincula nada: el bot responde que pida el enlace desde el perfil.

- **El enlace sirve una vez, para un solo chat y 10 minutos.** No existe, venció, ya se usó, lo
  reemplazó un pedido nuevo del usuario, lo abrió otro chat o el usuario se desactivó: el bot
  responde que el enlace no sirve. El mismo chat puede abrirlo varias veces.
- **`/start <token>` se atiende antes de mirar si el chat está vinculado.** Un chat vinculado a otra
  cuenta puede abrir un enlace; abrirlo no cambia la vinculación, que solo cambia con el contacto.
- **Un chat tiene un solo pedido abierto**: abrir un enlace suelta los otros pedidos que ese chat
  tenía abiertos, y manda el último que abrió. Si el chat abre el enlace de Ana y después el de
  Carlos, compartir el contacto de Ana ya no vincula nada; el de Carlos, sí. El pedido de Ana queda
  sin chat y puede abrirlo otro.
- **El `phone` se compara con el que la cuenta tiene al compartir**: cambiarlo en el perfil con el
  enlace abierto cuenta, siempre que el nuevo esté admitido. Un `phone` fuera de la lista (o una
  cuenta desactivada tras abrir el enlace) no vincula.
- **Un número vinculado en otra cuenta la desvincula.** Al vincular, cualquier otra cuenta con un
  chat vinculado y el mismo `phone`, o con ese mismo chat, queda desvinculada (conserva su `phone`),
  y el bot avisa a su chat, en su idioma, con el aviso de desvinculación. Dos cuentas pueden declarar
  el mismo celular, pero solo una lo tiene vinculado. Un fallo del aviso no deshace la vinculación.
  Una cuenta con el chat guardado y el `phone` sin admitir también se libera, sin aviso.
- La lista de admitidos se mantiene a mano, como la del alta, y un teléfono de la lista no admite
  el alta.

Desde ahí, en cada mensaje, el chat cuenta como vinculado solo si su usuario sigue activo y su
`phone` sigue admitido: quitar el teléfono de la lista corta el acceso desde el siguiente mensaje, y
cambiar el `phone` desde el perfil desvincula el chat. Un usuario tiene un solo chat: el último que
vinculó, y vincular otro deja el anterior sin aviso. El resultado se ve en `telegramLinked` de
[`GET /api/users/me`](usuarios.md).

**Solo chats privados.** En un grupo, supergrupo o canal el chat es de todos sus miembros, así que
el bot nunca lo vincula ni lo trata como vinculado.

| Mensaje | Respuesta del bot | Teclado |
|---|---|---|
| De un chat no privado, traiga o no un contacto | `Este bot solo atiende chats privados.` | — |
| `/start <token>` de un chat privado, vinculado o no, con un enlace que sirve | `Comparte tu número con el botón de abajo para terminar de vincular este chat.` Igual al abrirlo otra vez desde el mismo chat. No cambia la vinculación | Botón «Compartir mi número» |
| `/start <token>` con un enlace que no sirve (no existe, venció, ya se usó, lo reemplazó otro pedido, lo abrió otro chat o su usuario se desactivó) | `Este enlace ya no sirve. Pide uno nuevo desde tu perfil en la web.` Sin llamar al asistente ni cambiar ningún pedido | Quita el botón |
| De un chat vinculado, con `/start` sin parámetro, o con un contacto sin enlace abierto | `Hola, <nombre>. Este chat ya está vinculado a tu cuenta de FinanceApp.` | — |
| De un chat vinculado, con `/desvincular` (con o sin algo después) | Ver *Desvincular desde el bot* | Botones «Desvincular» y «Cancelar» |
| De un chat vinculado, con otro contenido | Ver *Hablar con el asistente* | — |
| De un chat sin vincular y sin enlace abierto, con texto, foto, audio, un contacto (aun el propio) o `/desvincular` | `Este chat todavía no está vinculado a una cuenta de FinanceApp. Para vincularlo, pide el enlace desde tu perfil en la web.` | Quita el botón |
| De un chat sin vincular que abrió un enlace vigente, con cualquier cosa que no sea el contacto | Otra vez `Comparte tu número con el botón de abajo para terminar de vincular este chat.`, sin llamar al asistente | Botón «Compartir mi número» |
| Con el enlace abierto y un contacto ajeno (sin `user_id`, o distinto del `from.id`) | `Solo puedo vincular este chat con tu propio número. Compártelo con el botón de abajo.` El pedido no se borra | Botón «Compartir mi número» |
| Con el enlace abierto y el contacto propio con un teléfono que no es el `phone` de la cuenta del enlace (o sin formato E.164 tras agregarle el `+`) | `Ese número no es el celular de la cuenta que pidió el enlace. Revisa el celular de tu perfil y vuelve a compartirlo.` El pedido no se borra | Botón «Compartir mi número» |
| Con el enlace abierto y el contacto propio con el `phone` de la cuenta, pero sin admitir | `No pude vincular este chat con ese número.` | Quita el botón |
| Con el enlace abierto y el contacto propio con un teléfono que vincularía, de un usuario gratis | `Telegram requiere acceso total.` El pedido no se borra | Quita el botón |
| Con el enlace abierto y el contacto propio con un teléfono que vincula | `Hola, <nombre>. Este chat quedó vinculado a tu cuenta de FinanceApp.` Antes, si el chat estaba vinculado a otra cuenta, el aviso de desvinculación para esa cuenta | Quita el botón |

Con un enlace abierto, el bot ya sabe qué cuenta pide la vinculación, así que dice cuándo el número
no es el suyo; el texto genérico `No pude vincular…` queda solo para el celular sin admitir. Los
teléfonos no quedan en los logs.

**Hablar con el asistente** (FIN-61). Un texto, una nota de voz, un audio o una foto de un chat
privado vinculado llegan al asistente como el usuario del chat y por el canal de Telegram: lo que
registra queda con `origin` `TELEGRAM`. El texto o el pie va como texto; la foto más grande, la nota
de voz o el audio, como archivo. El bot descarga el archivo de la Bot API (`getFile`) y no lo
guarda. El tipo y el tope de 5 MB los decide el asistente, como en
[`POST /api/assistant/messages`](asistente.md); si Telegram ya declara más de 5 MB, el bot ni lo
descarga.

| El asistente… | Respuesta del bot | Teclado |
|---|---|---|
| Registra | `Registré N movimiento(s) sin confirmar:` y cada uno con el número que le dio el asistente, con tipo, cuenta (`origen → destino` en una transferencia), categoría, monto (`45.000 COP`), la línea `Cuotas: N` (`Installments: N` en inglés) si tiene más de una, descripción y fecha en su formato y en la zona del usuario. Cierra con `Si no los confirmas aquí, quedan en Pendientes de la web.` | Botones «Confirmar» y «Descartar» del grupo |
| Corrige, confirma o descarta (FIN-269, FIN-270) | El `message` del asistente («Corregí el movimiento 1.») y cada movimiento que **sigue pendiente** del grupo, en el formato del registro y con el número que le dio el asistente (un confirmado o descartado no se renumera). Cierra con `Si no los confirmas aquí, quedan en Pendientes de la web.` Si no queda ninguno, solo el `message` | Botones «Confirmar» y «Descartar» del grupo; sin ellos si no queda ninguno |
| Consulta movimientos | El rango, cuántos son, ingresos, gastos y neto, y una línea por movimiento (fecha · tipo · monto · descripción · cuenta · categoría), hasta 20. Si hay más: `y N más. La lista completa está en la web.` | — |
| Consulta el saldo | El rango, ingresos, gastos, neto, neto desde siempre, y una línea por cuenta: `Billetera: 120.000 COP`. Una tarjeta con cupo disponible (aun en 0) muestra el cupo en lugar de su saldo: `Visa: 4.342.000 COP disponible`; sin cupo cargado, su saldo como cualquier cuenta | — |
| Pide una aclaración o no hace lo pedido | Su `message`, tal cual | — |
| Alcanza el cupo de mensajes | `Alcanzaste el límite de mensajes del asistente. Intenta de nuevo en N segundos.` | — |

El chat vinculado comparte con la web el cupo del usuario en la instancia que recibe el mensaje.
Si se agota, el webhook responde 200 y el bot envía el aviso en el idioma del perfil. La espera se
redondea hacia arriba a segundos enteros, igual que `Retry-After` en la web. El mensaje rechazado
queda fuera del conteo y no llega al modelo.

Si una lista no cabe en 4096 caracteres, el mensaje muestra los primeros que quepan y dice cuántos
faltan; los botones de un registro siguen actuando sobre todo el grupo.

| Mensaje de un chat vinculado | Respuesta del bot |
|---|---|
| Sin texto, nota de voz, audio, foto ni contacto (video, documento, sticker, ubicación) | `Solo entiendo texto, notas de voz, audios y fotos.` Sin llamar al asistente |
| Con un texto o pie de más de 1000 caracteres | `El mensaje es demasiado largo. Escribe hasta 1000 caracteres.` Sin llamar al asistente ni descargar el archivo |
| Con un archivo de más de 5 MB o de un tipo que el asistente no admite | `No pude leer ese archivo. Manda una foto o una nota de voz de hasta 5 MB.` Sin llamar al modelo |
| Si el modelo falla, Telegram no entrega el archivo, o no se puede leer el chat o anotar el update | `No pude procesar tu mensaje. Intenta de nuevo en un momento.` Sin crear nada |

**Los botones Confirmar y Descartar.** Sus datos son `confirmar:<groupId>` y `descartar:<groupId>`.
El usuario sale siempre del chat vinculado, nunca del botón: el core solo confirma un grupo con
movimientos de ese usuario. Todo botón cierra primero la espera del cliente
(`answerCallbackQuery`).

| Botón | Respuesta del bot | Botones del mensaje |
|---|---|---|
| Confirmar, con el grupo pendiente | `Listo, guardé N movimiento(s).` | Los quita |
| Descartar, con el grupo pendiente | `Descarté los movimientos. No se guardó nada.` | Los quita |
| Con un grupo que ya no tiene pendientes del usuario (ya resuelto, o de otro) | `Esos movimientos ya no están pendientes.` | Los quita |
| Si confirmar o descartar falla por otra causa (una regla del alta, la base) | `No pude guardar los movimientos ahora. Intenta de nuevo o revísalos en Pendientes de la web.` | Los deja |
| De un chat no privado, o sin vincular | El texto de chat no privado o de chat sin vincular, sin tocar el grupo | — |
| Con datos que no son de Confirmar ni de Descartar, o sin su mensaje | Nada | — |

Quitar los botones usa `editMessageReplyMarkup`; si falla, el mensaje con el resultado sale igual.

**Desvincular desde el bot** (FIN-149). `/desvincular` en un chat vinculado no llega al asistente: el
bot responde `¿Quieres desvincular este chat de tu cuenta de FinanceApp? Para volver a vincularlo
tendrás que pedir el enlace desde tu perfil.` con dos botones inline, `desvincular:confirmar` y
`desvincular:cancelar`. Como con Confirmar y Descartar, el usuario sale del chat vinculado, no del
botón, y todo botón cierra primero la espera.

| Botón | Qué hace | Respuesta del bot | Botones del mensaje |
|---|---|---|---|
| Desvincular | Quita el chat al usuario. Conserva su `phone` y no toca la lista de admitidos. Olvida su conversación con el asistente en Telegram | El aviso de desvinculación de [`DELETE /api/users/me/telegram`](usuarios.md): `Este chat se desvinculó de tu cuenta de FinanceApp. Para volver a vincularlo, pide el enlace desde tu perfil en la web.` | Los quita |
| Desvincular, si no se puede quitar el chat | Nada | `No pude procesar tu mensaje. Intenta de nuevo en un momento.` | Los deja |
| Cancelar | Nada | `Listo, este chat sigue vinculado a tu cuenta de FinanceApp.` | Los quita |
| Cualquiera de los dos, de un chat sin vincular | Nada | El texto de chat sin vincular | — |

El chat vuelve a vincularse pidiendo otro enlace desde el perfil y abriéndolo, como la primera vez. El comando no está en el
menú del bot: se escribe a mano.

**Plan gratis** (FIN-171). Un chat vinculado a un usuario gratis no recibe respuesta a nada: texto,
foto, nota de voz, audio, contacto, `/start`, `/desvincular` ni botones. Se exceptúan `/start <token>` y el
contacto compartido con un enlace abierto, que siguen la vinculación. El mensaje no llega al
asistente y el archivo no se descarga. Un botón solo cierra la espera del cliente
(`answerCallbackQuery`): no confirma, no descarta ni desvincula, y no quita los botones del mensaje.
El webhook responde 200 y el update queda anotado como atendido. El plan se consulta en cada update:
el vínculo y `telegramLinked` se conservan, y con acceso total otra vez el siguiente mensaje se
atiende sin volver a vincular. Desvincular desde el perfil, con
[`DELETE /api/users/me/telegram`](usuarios.md), sigue disponible para un usuario gratis.

- Si Telegram no acepta un mensaje o no responde, el webhook responde 200 igual: Telegram reintenta
  todo update que no recibe 2xx. El fallo queda en el log con su status, sin la URL con el token.
- Ni los teléfonos ni el texto del usuario quedan en los logs: un fallo deja solo el tipo de la
  excepción.

| Status | `code` | `field` | Cuándo |
|---|---|---|---|
| 400 | `JSON_PARSING_ERROR` | `body` | El cuerpo no es JSON |
| 400 | `VALIDATION_ERROR` | `updateId` | Falta `update_id` |
| 400 | `VALIDATION_ERROR` | `message.chat` o `message.chat.id` | Llega `message` sin chat, o el chat sin id |
| 400 | `VALIDATION_ERROR` | `callbackQuery.id` | Llega `callback_query` sin `id` |
| 401 | `UNAUTHENTICATED` | `authorization` | Falta la cabecera del secreto o no coincide. Lleva `WWW-Authenticate: Telegram` |

### Textos en inglés

En inglés el bot manda estos textos en lugar de los de las tablas de arriba.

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
| Alcanzaste el límite de mensajes del asistente. Intenta de nuevo en N segundos. | You reached the assistant message limit. Try again in N seconds. |
| No pude procesar tu mensaje. Intenta de nuevo en un momento. | I could not process your message. Try again in a moment. |
| Solo entiendo texto, notas de voz, audios y fotos. | I only understand text, voice notes, audio and photos. |
| El mensaje es demasiado largo. Escribe hasta 1000 caracteres. | The message is too long. Write up to 1000 characters. |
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
