## ADDED Requirements

### Requirement: Los textos fijos del bot salen en el idioma del usuario vinculado
Todo lo que el bot envía a un chat privado vinculado SHALL salir en el idioma guardado de su usuario
(`es` o `en`), leído en cada update: el saludo, la confirmación de `/desvincular` y su cancelado, el
registro con sus rótulos y nombres de tipo, el saldo, los movimientos, lo guardado o descartado con
los botones, el contenido o archivo no admitido y los textos de reintentar y de no guardado. Los
textos de los botones SHALL salir en el mismo idioma. Los montos SHALL usar los separadores de
`es-CO` en español y de `en-US` en inglés, seguidos del código de la moneda; las fechas SHALL seguir
como `dd/mm/aaaa` en los dos idiomas. Los nombres de cuentas y categorías y la descripción de un
movimiento MUST NOT traducirse. Los textos en español son los que fija el resto de esta spec; los
ingleses, los de *Los textos del bot en inglés*.

#### Scenario: Saludo a un usuario en inglés
- **WHEN** llega el texto `/start` del chat 777001, vinculado a Ana, con idioma `en`
- **THEN** el bot envía «Hi, Ana. This chat is already linked to your FinanceApp account.»

#### Scenario: Registro de un usuario en inglés
- **WHEN** el asistente registra para Ana, con idioma `en`, un gasto de 45000.5 COP en Billetera,
  categoría Mercado, descripción «Almuerzo», hoy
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
- **WHEN** el asistente registra para Ana, con idioma `es`, el mismo gasto
- **THEN** el bot envía «Registré 1 movimiento sin confirmar:» con «Monto: 45.000,5 COP» y los
  botones «Confirmar» y «Descartar»

#### Scenario: Cambio de idioma desde el perfil
- **WHEN** Ana, con idioma `es`, cambia su idioma a `en` con `PATCH /api/users/me` y después manda
  `/start` desde su chat
- **THEN** el bot envía el saludo en inglés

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

#### Scenario: Cambio de celular e idioma en el mismo PATCH
- **WHEN** Ana, con idioma `es`, pide `PATCH /api/users/me` con otro `phone` y `language` `en`
- **THEN** el bot envía a su chat el aviso en inglés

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
| 1 movimiento / N movimientos | 1 transaction / N transactions |
| y N más. | and N more. |
| La lista completa está en la web. | The full list is on the web. |
| Botones: Compartir mi número, Confirmar, Descartar, Desvincular, Cancelar | Buttons: Share my number, Confirm, Discard, Unlink, Cancel |

#### Scenario: Saldo en inglés
- **WHEN** Ana, con idioma `en`, pregunta su saldo del 01/10/2026 al 28/10/2026
- **THEN** el bot envía «From 01/10/2026 to 28/10/2026:» seguido de «Income: », «Expenses: »,
  «Net: », «All-time net: » con los montos en formato `en-US`, y «Accounts:» con una línea por
  cuenta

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
