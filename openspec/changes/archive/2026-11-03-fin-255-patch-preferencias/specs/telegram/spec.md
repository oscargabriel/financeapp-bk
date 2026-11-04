# Spec Delta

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
