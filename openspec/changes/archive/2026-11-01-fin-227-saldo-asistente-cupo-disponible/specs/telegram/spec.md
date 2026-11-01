## MODIFIED Requirements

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
- **WHEN** Ana, con idioma `en`, pregunta su saldo del 01/10/2026 al 28/10/2026
- **THEN** el bot envía «From 01/10/2026 to 28/10/2026:» seguido de «Income: », «Expenses: »,
  «Net: », «All-time net: » con los montos en formato `en-US`, y «Accounts:» con una línea por
  cuenta

#### Scenario: Tarjeta con cupo en inglés
- **WHEN** Ana, con idioma `en`, pregunta su saldo y su tarjeta Visa tiene 4.342.000 COP de cupo disponible
- **THEN** la línea de esa cuenta es `Visa: 4,342,000 COP available`

#### Scenario: Movimientos recortados en inglés
- **WHEN** Ana, con idioma `en`, consulta un rango con 25 movimientos
- **THEN** el bot envía «From <desde> to <hasta>: 25 transactions.», los primeros 20 y «and 5 more.
  The full list is on the web.»
