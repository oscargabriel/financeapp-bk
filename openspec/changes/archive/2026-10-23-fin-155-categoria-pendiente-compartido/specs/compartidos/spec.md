## MODIFIED Requirements

### Requirement: Gasto compartido
Un gasto con partes SHALL registrarse para quien paga como cualquier gasto: en su cuenta y su
categoría, por el total, y moviendo su saldo igual. Por cada parte SHALL crearse para esa persona un
gasto `PENDING` por el monto de la parte, en su moneda, sin cuenta, con la categoría que dice
«Categoría del pendiente de quien debe», con la descripción y la fecha del gasto, con `sharedBy`
quien pagó y con un `groupId` propio.

#### Scenario: El total en la cuenta de quien paga
- **WHEN** A registra un gasto compartido de 90000 en su cuenta con saldo 200000 y partes de 30000 para B y C
- **THEN** el `currentBalance` de la cuenta de A baja 90000

#### Scenario: El pendiente de quien debe
- **WHEN** B pide `GET /api/transactions/pending` después de que A compartió con él 30000 de «Cena» en su categoría «Mercado», y B también tiene «Mercado»
- **THEN** sale un gasto `PENDING` de 30000 con `accountId` en `null`, `categoryId` de la «Mercado» de B, `description` «Cena», el `occurredAt` del gasto de A, `sharedBy` con el correo y el nombre de A y un `groupId` que no comparte con nadie

#### Scenario: Gasto compartido en otra moneda
- **WHEN** A registra un gasto de 90 USD con una cuenta en COP y una parte de 30 USD para B
- **THEN** el gasto de A entra convertido a COP y `PENDING`, como todo lo convertido, y B recibe un pendiente de 30 en USD

#### Scenario: Gasto compartido con fecha futura
- **WHEN** A registra un gasto compartido con fecha posterior a hoy
- **THEN** el gasto de A queda programado, y el pendiente de B tiene la misma fecha y sale con `"scheduled": true`

#### Scenario: El pendiente no mueve saldos de quien debe
- **WHEN** B tiene el pendiente compartido sin aprobar
- **THEN** ninguna cuenta de B cambia de saldo

### Requirement: Aprobar un pendiente compartido
`POST /api/transactions/{id}/approve` sobre un pendiente sin cuenta SHALL exigir un cuerpo con
`accountId` del usuario. `categoryId` SHALL exigirse si el pendiente no trae categoría; si la trae,
SHALL ser opcional y, si llega, reemplazarla. La categoría que queda SHALL ser del usuario, viva y
del tipo del pendiente. SHALL confirmarlo con esa cuenta y esa categoría, moviendo el saldo, y
responder 200 con el movimiento completo.

#### Scenario: Aprobar un ingreso compartido
- **WHEN** B aprueba el ingreso pendiente de 60000 de una transferencia compartida con `{accountId, categoryId}` de una categoría de ingreso
- **THEN** la respuesta es 200 con `"status": "CONFIRMED"`, esa cuenta y esa categoría, y el saldo de la cuenta de B sube 60000

#### Scenario: Aprobar sin cuerpo
- **WHEN** B aprueba sin cuerpo su pendiente compartido, que trae la categoría «Mercado» de B
- **THEN** la respuesta es 400 con un solo error `VALIDATION_ERROR`, en `accountId`, y el pendiente sigue pendiente

#### Scenario: Aprobar sin cuerpo un pendiente sin categoría
- **WHEN** B aprueba sin cuerpo un pendiente compartido que llegó sin categoría
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `accountId` y otro en `categoryId`, y el pendiente sigue pendiente

#### Scenario: Aprobar con solo la cuenta un pendiente con categoría
- **WHEN** B aprueba con `{"accountId": ...}` propio su pendiente compartido, que trae su categoría «Mercado»
- **THEN** la respuesta es 200 con `"status": "CONFIRMED"`, esa cuenta y el `categoryId` de la «Mercado» de B

#### Scenario: Cambiar la categoría que trae el pendiente
- **WHEN** B aprueba su pendiente compartido, que trae «Tecnología», con `{accountId, categoryId}` de su «Restaurantes»
- **THEN** la respuesta es 200 con `"status": "CONFIRMED"` y el `categoryId` de «Restaurantes»

#### Scenario: Aprobar con solo la cuenta un pendiente sin categoría
- **WHEN** B aprueba con `{"accountId": ...}` propio un pendiente compartido que llegó sin categoría
- **THEN** la respuesta es 400 con un solo error `VALIDATION_ERROR`, en `categoryId`, y el pendiente sigue pendiente

#### Scenario: La categoría que trae el pendiente se borró
- **WHEN** B borra la categoría que trae su pendiente compartido y después lo aprueba con `{"accountId": ...}` propio
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en `categoryId`, y el pendiente sigue pendiente

## ADDED Requirements

### Requirement: Categoría del pendiente de quien debe
Al compartir un gasto, el pendiente de cada persona SHALL traer `categoryId` de una categoría viva
suya de `EXPENSE` o `BOTH` cuyo nombre sea igual al de la categoría de quien pagó, sin distinguir
mayúsculas ni tildes. Con varias así, SHALL usarse la que coincide también en las tildes. Sin
ninguna así, o con varias y ninguna igual en tildes, SHALL llegar en `null`. Se resuelve al
compartir y no cambia después.

#### Scenario: Mismo nombre con otras mayúsculas y sin tildes
- **WHEN** A comparte con B un gasto de su categoría «Café», y B tiene una sola categoría de gasto con ese nombre, «CAFE»
- **THEN** el pendiente de B trae el `categoryId` de «CAFE»

#### Scenario: Dos candidatas, una con las mismas tildes
- **WHEN** A comparte con B un gasto de su categoría «Tecnología», y B tiene «Tecnología» y «Tecnologia», las dos de gasto
- **THEN** el pendiente de B trae el `categoryId` de su «Tecnología»

#### Scenario: Dos candidatas y ninguna con las mismas tildes
- **WHEN** A comparte con B un gasto de su categoría «Café», y B tiene «Cafe» y «Cafè», las dos de gasto
- **THEN** el pendiente de B trae `"categoryId": null`

#### Scenario: Sin una categoría con ese nombre
- **WHEN** A comparte con B un gasto de su categoría «Club de lectura», y B no tiene ninguna con ese nombre
- **THEN** el pendiente de B trae `"categoryId": null` y `"accountId": null`

#### Scenario: La categoría con ese nombre es de ingreso
- **WHEN** A comparte con B un gasto de su categoría «Regalos», y la «Regalos» de B es `INCOME`
- **THEN** el pendiente de B trae `"categoryId": null`

#### Scenario: La categoría con ese nombre es de los dos tipos
- **WHEN** A comparte con B un gasto de su categoría «Regalos», y la «Regalos» de B es `BOTH`
- **THEN** el pendiente de B trae el `categoryId` de esa «Regalos»

#### Scenario: La categoría con ese nombre está borrada
- **WHEN** A comparte con B un gasto de su categoría «Mercado», y B borró su «Mercado»
- **THEN** el pendiente de B trae `"categoryId": null`

#### Scenario: Cada persona con su categoría
- **WHEN** A comparte un gasto de «Mercado» con B, que tiene «Mercado», y con C, que no tiene ninguna con ese nombre
- **THEN** el pendiente de B trae el `categoryId` de su «Mercado» y el de C trae `"categoryId": null`

#### Scenario: El ingreso de una transferencia compartida
- **WHEN** A comparte una transferencia de su categoría de gasto «Mercado» con B, que también tiene «Mercado»
- **THEN** el ingreso pendiente de B trae `"categoryId": null`

#### Scenario: El ingreso de quien pagó
- **WHEN** B paga su parte de un gasto de «Mercado» de A
- **THEN** el ingreso pendiente que recibe A trae `"categoryId": null`
