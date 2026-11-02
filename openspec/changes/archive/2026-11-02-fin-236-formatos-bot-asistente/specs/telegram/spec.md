# Spec Delta

## ADDED Requirements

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
- **WHEN** Ana cambia su `dateFormat` con `PATCH /api/users/me` y después pregunta su saldo desde su chat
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

## MODIFIED Requirements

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
- **WHEN** Ana, con idioma `es`, cambia su idioma a `en` con `PATCH /api/users/me` y después manda
  `/start` desde su chat
- **THEN** el bot envía el saludo en inglés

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
