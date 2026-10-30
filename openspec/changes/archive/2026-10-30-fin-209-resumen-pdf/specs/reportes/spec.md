# Spec Delta

## ADDED Requirements

### Requirement: PDF de resumen general de un rango
`GET /api/reports/summary/pdf` con `from` y `to` (`YYYY-MM-DD`, inclusivos, sin tope de rango) SHALL
responder 200 con `Content-Type: application/pdf` y
`Content-Disposition: attachment; filename="resumen-<from>-<to>.pdf"`, o
`filename="summary-<from>-<to>.pdf"` si el idioma del usuario es inglés.

#### Scenario: Mes en curso del escenario
- **WHEN** el usuario del escenario pide el resumen del primer al último día del mes en curso
- **THEN** la respuesta es 200, `application/pdf`, con `filename="resumen-<primer día>-<último día>.pdf"` y un cuerpo que empieza por `%PDF`

#### Scenario: Usuario en inglés
- **WHEN** un usuario con idioma `en` pide el resumen de `2026-10-01` a `2026-10-31`
- **THEN** la respuesta es 200 con `filename="summary-2026-10-01-2026-10-31.pdf"`

#### Scenario: Rango de varios años
- **WHEN** el usuario pide el resumen de `2020-01-01` a `2026-12-31`
- **THEN** la respuesta es 200 con el PDF: no hay tope de rango

### Requirement: Movimientos que entran en el resumen general
El resumen general SHALL tomar los movimientos confirmados de tipo `INCOME` y `EXPENSE` del rango,
con el día cortado en la zona del usuario, como `GET /api/reports/transactions`. Las transferencias
(también los pagos de tarjeta), los pendientes y los programados SHALL quedar fuera de todo total,
sección y detalle.

#### Scenario: Transferencias del escenario
- **WHEN** el usuario del escenario pide el resumen del mes en curso, que tiene 2 transferencias
- **THEN** ninguna transferencia aparece en el detalle ni suma en los totales

#### Scenario: Un programado del rango
- **WHEN** el rango incluye un gasto con fecha posterior al momento de la petición
- **THEN** el gasto no aparece en el detalle ni suma en los totales ni en el número de movimientos

#### Scenario: Un pendiente del rango
- **WHEN** el usuario tiene un gasto pendiente de aprobar dentro del rango
- **THEN** el gasto no aparece en el PDF

### Requirement: Encabezado del resumen general
El PDF SHALL abrir con el rango, la moneda base del usuario, el total de ingresos, el total de
gastos, el neto (ingresos menos gastos) y el número de movimientos que entran, todo en la moneda
base con la tasa de la fecha de cada movimiento.

#### Scenario: Totales del mes en curso del escenario
- **WHEN** el usuario del escenario pide el resumen del mes en curso
- **THEN** el encabezado muestra moneda `COP`, ingresos 5.300.000, gastos 1.905.500, neto 3.394.500 y 13 movimientos

#### Scenario: Neto negativo
- **WHEN** el rango solo tiene gastos por 620.000
- **THEN** el encabezado muestra ingresos 0, gastos 620.000 y neto -620.000

### Requirement: Resumen por categoría del resumen general
El PDF SHALL traer un bloque de ingresos y uno de gastos. Cada categoría con movimientos en el rango
SHALL salir en el bloque de su tipo con su total, su porcentaje dentro de ese tipo (un decimal) y su
número de movimientos, de mayor a menor total y, en empate, por nombre. Los totales SHALL cuadrar
con `totalsByCategory` del mismo rango.

#### Scenario: Categorías del mes en curso del escenario
- **WHEN** el usuario del escenario pide el resumen del mes en curso
- **THEN** cada categoría tiene el mismo total y número de movimientos que su entrada en `totalsByCategory` de `GET /api/reports/transactions` para ese rango, y los porcentajes de cada bloque suman 100 % salvo el redondeo

#### Scenario: Categoría borrada
- **WHEN** una categoría con un gasto del rango fue borrada
- **THEN** sale en el bloque de gastos con el nombre que tenía al borrarse

#### Scenario: Un tipo sin movimientos
- **WHEN** el rango solo tiene gastos
- **THEN** el bloque de ingresos muestra que no hay ingresos en el rango, sin tabla

### Requirement: Detalle del resumen general
El detalle SHALL listar ingresos y gastos juntos, del más reciente al más antiguo, con fecha en la
zona del usuario, tipo, descripción, categoría, cuenta y monto en la moneda base. Cuando la moneda de
la cuenta es otra que la base, SHALL agregar el monto en la moneda de la cuenta con su código.

#### Scenario: Gasto en la moneda base
- **WHEN** el rango tiene un gasto de 50.000 COP en una cuenta en COP y la moneda base es `COP`
- **THEN** su fila muestra 50.000 COP y ningún monto en otra moneda

#### Scenario: Gasto en una cuenta en dólares
- **WHEN** el rango tiene un gasto de 10 USD en una cuenta en USD y la moneda base es `COP`
- **THEN** su fila muestra el monto en COP con la tasa de su fecha y además 10 USD

#### Scenario: Gasto de una cuenta borrada
- **WHEN** una cuenta con un gasto del rango fue borrada
- **THEN** la fila muestra el nombre que tenía la cuenta

#### Scenario: Orden del detalle
- **WHEN** el rango tiene un ingreso del día 5 y un gasto del día 10
- **THEN** el gasto sale antes que el ingreso

### Requirement: Rango sin ingresos ni gastos en el resumen general
Un rango sin ingresos ni gastos que entren SHALL responder 200 con el PDF: encabezado con totales en
cero y un aviso de que el rango no tiene movimientos en lugar del resumen por categoría y el detalle.

#### Scenario: Rango vacío
- **WHEN** el usuario pide el resumen de un rango sin movimientos
- **THEN** la respuesta es 200 con el PDF, que muestra totales en cero y el aviso, sin tablas

#### Scenario: Rango con solo transferencias
- **WHEN** el rango solo tiene transferencias
- **THEN** la respuesta es 200 con el PDF y el aviso

### Requirement: Idioma del resumen general
Textos, fechas y montos del PDF SHALL salir en el idioma del usuario: `es-CO` para `es` y `en-US`
para `en`. Los nombres de categorías y cuentas y las descripciones SHALL salir tal como están
guardados.

#### Scenario: Usuario en español
- **WHEN** un usuario con idioma `es` pide el resumen
- **THEN** los rótulos salen en español, las fechas del detalle como `dd/MM/yyyy` y los montos con punto de miles y coma decimal

#### Scenario: Usuario en inglés
- **WHEN** un usuario con idioma `en` pide el resumen
- **THEN** los rótulos salen en inglés, las fechas del detalle como `MM/dd/yyyy` y los montos con coma de miles y punto decimal

### Requirement: Validación de los parámetros del resumen general
`from` y `to` SHALL ser obligatorios con formato `YYYY-MM-DD`. Un parámetro inválido SHALL responder
400 en JSON con un error `VALIDATION_ERROR` en el campo del parámetro, sin generar el PDF; `from`
posterior a `to` SHALL responder en el campo `from`.

#### Scenario: Falta from
- **WHEN** el usuario pide el resumen sin `from`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: Falta to
- **WHEN** el usuario pide el resumen sin `to`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`

#### Scenario: Formato inválido
- **WHEN** `to` vale `2026-10-1` o `2026/10/01`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `to`

#### Scenario: Fecha inexistente
- **WHEN** `from` vale `2026-02-30`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

#### Scenario: from posterior a to
- **WHEN** `from` es `2026-10-31` y `to` es `2026-10-01`
- **THEN** la respuesta es 400 con un error `VALIDATION_ERROR` en el campo `from`

### Requirement: Resumen general autenticado con JWT
`GET /api/reports/summary/pdf` SHALL exigir un Bearer JWT válido y SHALL contener solo los
movimientos del usuario del token. Sin credencial, o con la credencial Basic compartida de `/auth/*`
y `/status`, SHALL responder 401.

#### Scenario: Sin credencial
- **WHEN** se pide el resumen sin cabecera `Authorization`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization` y `WWW-Authenticate: Bearer`

#### Scenario: Con la credencial Basic compartida
- **WHEN** se pide el resumen con el Basic válido de `/auth/*`
- **THEN** la respuesta es 401 con un error `UNAUTHENTICATED` en el campo `authorization`

#### Scenario: Otro usuario con movimientos en el rango
- **WHEN** otro usuario tiene un gasto en el mes y el usuario del escenario pide su resumen del mes
- **THEN** el gasto del otro usuario no aparece y los totales son los del escenario
