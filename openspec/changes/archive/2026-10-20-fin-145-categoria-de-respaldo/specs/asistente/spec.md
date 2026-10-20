# Spec Delta

## MODIFIED Requirements

### Requirement: Categoría que el usuario no nombra
La instrucción que el asistente envía al modelo SHALL pedirle que, si el usuario no nombra la
categoría de un gasto o un ingreso, la deduzca de lo que describe, solo entre las categorías del
usuario que aplican a ese tipo; que elija la más probable si caben varias, y que la omita solo si no
encaja ninguna. SHALL pedirle también que no deduzca la cuenta. La categoría que envíe el modelo
SHALL resolverse igual que una nombrada por el usuario. Un gasto o un ingreso que llegue sin
categoría SHALL registrarse en la categoría de respaldo del usuario para ese tipo («Otros gastos» u
«Otros ingresos»), sin pedir aclaración; un producto de recibo sin categoría SHALL tomar antes su
`categoria_recibo`.

#### Scenario: La instrucción pide deducir la categoría y no la cuenta
- **WHEN** el asistente consulta al modelo
- **THEN** la instrucción de sistema y la descripción de `categoria` en `crear_movimiento` piden deducir la categoría de lo que describe el usuario cuando no la nombra, elegir la más probable si caben varias y omitirla solo si no encaja ninguna, y la instrucción pide enviar la cuenta vacía cuando el usuario no la nombra

#### Scenario: Gasto sin categoría
- **WHEN** el modelo llama `crear_movimiento` con `tipo` `EXPENSE` y sin `categoria`
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"`, un gasto pendiente con `category` «Otros gastos», y el `message` lo nombra

#### Scenario: Ingreso sin categoría
- **WHEN** el modelo llama `crear_movimiento` con `tipo` `INCOME` y sin `categoria`
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y un ingreso pendiente con `category` «Otros ingresos»

#### Scenario: Categoría que el usuario no tiene
- **WHEN** el modelo llama `crear_movimiento` con un gasto cuya `categoria` no es ninguna de gasto del usuario
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, un `message` que nombra la categoría enviada y las categorías de gasto del usuario, `group` en `null`, y `GET /api/transactions/pending` no cambia

#### Scenario: Producto sin categoría con la del recibo
- **WHEN** el modelo llama `crear_movimiento` con un producto de `recibo` 1 sin `categoria` y con `categoria_recibo` Mercado
- **THEN** el producto queda en Mercado

#### Scenario: Producto sin categoría ni la del recibo
- **WHEN** el modelo llama `crear_movimiento` con un producto de `recibo` 1 sin `categoria` ni `categoria_recibo`
- **THEN** el producto queda en «Otros gastos»

#### Scenario: Gasto sin categoría con el modelo real
- **WHEN** con Gemini el usuario escribe «Gaste 20mil en la sex Shop con visa gold»
- **THEN** la respuesta no pide la categoría: si la cuenta se resuelve, es `CREATE_TRANSACTION` con un gasto pendiente de 20000 en «Otros gastos» o en la categoría de gasto que el modelo juzgue más probable

### Requirement: Lo que falta para el total del recibo
Para cada valor de `recibo` entre las llamadas a `crear_movimiento` de un mensaje, si alguna de esas
llamadas trae un `total_recibo` válido (un número mayor que cero con las reglas del monto del alta) y
la suma de sus `monto` es menor, el asistente SHALL agregar al grupo, después del último movimiento de
ese recibo, un gasto con la descripción «Otros» por la diferencia, con la cuenta y la fecha de la
primera llamada de ese recibo y la categoría de su primer `categoria_recibo`, o la de su primera
llamada si ninguna lo trae, o la de respaldo de gasto si tampoco la trae. Ese gasto SHALL resolverse
y validarse como cualquier otro movimiento del mensaje, y el grupo SHALL sumar el total. Si ninguna
llamada del recibo trae un total válido, si algún `monto` del recibo no es válido, o si la suma es
igual o mayor que el total, el asistente SHALL NOT agregar nada. Las llamadas sin `recibo` SHALL NOT
contar para ningún recibo. La conversación de una aclaración SHALL guardar `recibo`, `total_recibo`
y `categoria_recibo` de cada movimiento entendido, y SHALL NOT guardar el «Otros», que se vuelve a
calcular al completarla.

#### Scenario: Los productos suman menos que el total
- **WHEN** el modelo llama `crear_movimiento` con dos gastos de `recibo` 1 por 28000 y 6000, los dos con `total_recibo` 38500 y `categoria_recibo` Mercado, en la cuenta Efectivo y con fecha 2026-10-13
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y un grupo de tres gastos pendientes: 28000, 6000 y uno de 4500 con la descripción «Otros», la cuenta Efectivo, la categoría Mercado y la misma fecha; el mensaje cuenta 3 movimientos

#### Scenario: Los productos suman el total
- **WHEN** los productos de un recibo suman exactamente su `total_recibo`
- **THEN** el grupo trae solo los productos

#### Scenario: Los productos suman más que el total
- **WHEN** los productos de un recibo suman 40000 y su `total_recibo` es 38500
- **THEN** el grupo trae solo los productos, con los montos que mandó el modelo

#### Scenario: Sin total
- **WHEN** ninguna llamada de un recibo trae `total_recibo`
- **THEN** el grupo trae solo los productos

#### Scenario: Total que no es un monto
- **WHEN** el `total_recibo` de un recibo es 0, negativo o no es un número
- **THEN** el grupo trae solo los productos, como si no se viera el total

#### Scenario: Dos recibos en un mensaje
- **WHEN** el modelo llama `crear_movimiento` con dos productos de `recibo` 1, cuyo total pide 1000 más, y después dos de `recibo` 2, cuyo total pide 500 más
- **THEN** el grupo trae en orden los dos productos del primero, su «Otros» de 1000, los dos del segundo y su «Otros» de 500

#### Scenario: Sin categoría del recibo
- **WHEN** las llamadas de un recibo al que le falta para el total no traen `categoria_recibo`
- **THEN** el «Otros» lleva la categoría de la primera llamada del recibo

#### Scenario: Sin ninguna categoría en el recibo
- **WHEN** a un recibo de dos productos le falta para el total y ninguna de sus llamadas trae `categoria` ni `categoria_recibo`
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y los dos productos y el «Otros» quedan en «Otros gastos»

#### Scenario: La categoría del recibo no existe
- **WHEN** a un recibo de dos productos le falta para el total y su `categoria_recibo` no es una categoría de gasto del usuario
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, un `message` que empieza por «Movimiento 3:» y nombra las categorías de gasto del usuario, y no se registra nada

#### Scenario: Un movimiento sin recibo junto a un recibo
- **WHEN** el modelo llama `crear_movimiento` con un gasto sin `recibo` de 15000 y dos productos de `recibo` 1 con un total que pide 1000 más
- **THEN** el «Otros» es de 1000: el gasto sin `recibo` no cuenta para el total

#### Scenario: Un recibo que pide aclarar la cuenta
- **WHEN** el modelo llama `crear_movimiento` con dos productos de `recibo` 1 sin cuenta y con un total que pide 1000 más, y el usuario responde la aclaración con la cuenta
- **THEN** la primera respuesta es `NEEDS_CLARIFICATION`, la conversación guarda los dos productos con `recibo`, `total_recibo` y `categoria_recibo`, y la segunda es `CREATE_TRANSACTION` con los dos productos y un solo «Otros» de 1000, en la cuenta aclarada
