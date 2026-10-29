## ADDED Requirements

### Requirement: Idioma de la respuesta del asistente
El `message` del asistente SHALL salir en el idioma guardado del usuario (`es` o `en`), en el chat
web y en el bot de Telegram, para todo `intent`: el registro, las aclaraciones, también las que
vienen de lo que rechaza el alta, el resumen de movimientos, el de saldo y lo no soportado. El
idioma lo decide la configuración del usuario: SHALL NOT cambiarlo el idioma del mensaje ni el de
`Accept-Language`. Fuera de `message`, la respuesta SHALL NOT cambiar.

#### Scenario: Registro de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje con el que el modelo llama `crear_movimiento` con una cuenta y una categoría suyas
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"`, el mismo `group` que con `es`, y un `message` en inglés que pide confirmar o descartar

#### Scenario: Aclaración de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje con el que el modelo llama `crear_movimiento` sin cuenta
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y un `message` en inglés que dice que falta la cuenta y nombra sus cuentas

#### Scenario: Consulta de movimientos de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje con el que el modelo llama `consultar_movimientos`
- **THEN** la respuesta es 200 con `"intent": "LIST_TRANSACTIONS"`, el mismo `report` que con `es`, y un `message` en inglés con el rango, cuántos movimientos y los totales

#### Scenario: Saldo de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje con el que el modelo llama `consultar_saldo`
- **THEN** la respuesta es 200 con `"intent": "GET_BALANCE"`, el mismo `balance` que con `es`, y un `message` en inglés con los totales del rango y el neto histórico

#### Scenario: No soportado en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje con el que el modelo no llama ninguna función
- **THEN** la respuesta es 200 con `"intent": "UNSUPPORTED"` y un `message` en inglés que lista lo que el asistente sabe hacer

#### Scenario: Lo que rechaza el alta, en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje cuyo movimiento el alta rechaza por una regla de validación
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y un `message` en inglés con los motivos, en el texto inglés de cada error

#### Scenario: Un usuario en español
- **WHEN** un usuario con idioma `es` envía los mismos mensajes
- **THEN** cada `message` sale en español, con los mismos textos que antes de este cambio

#### Scenario: Accept-Language no manda
- **WHEN** un usuario con idioma `es` envía un mensaje con `Accept-Language: en`
- **THEN** el `message` sale en español

#### Scenario: Aclaración en el bot
- **WHEN** un usuario con idioma `en` escribe por su chat vinculado de Telegram un mensaje con el que el modelo llama `crear_movimiento` sin cuenta
- **THEN** el bot envía la aclaración del asistente en inglés

### Requirement: Formato de los montos de la respuesta
Los montos dentro de `message` SHALL salir con el formato de número del idioma del usuario: `es-CO`
para `es` y `en-US` para `en`, con hasta cuatro decimales y seguidos del código de la moneda. Los
montos de `group`, `report` y `balance` SHALL NOT cambiar.

#### Scenario: Monto de un usuario en español
- **WHEN** un usuario con idioma `es` registra un gasto de 20000.5 en COP
- **THEN** `message` nombra «20.000,5 COP» y el `amount` del movimiento es 20000.5

#### Scenario: Monto de un usuario en inglés
- **WHEN** un usuario con idioma `en` registra un gasto de 20000.5 en COP
- **THEN** `message` nombra «20,000.5 COP» y el `amount` del movimiento es 20000.5

### Requirement: Mensajes en cualquier idioma
El asistente SHALL atender un mensaje igual sin importar el idioma en que esté escrito: el idioma
del mensaje SHALL NOT cambiar lo que se registra o se consulta ni el idioma de `message`. La
descripción de un movimiento SHALL guardarse con las palabras que decidió el modelo, sin traducirla,
y los nombres de cuentas y categorías SHALL salir en `message` tal como están guardados.

#### Scenario: Mensaje en inglés de un usuario en español
- **WHEN** un usuario con idioma `es` envía un mensaje en inglés con el que el modelo llama `crear_movimiento` con la descripción «lunch»
- **THEN** la respuesta es `CREATE_TRANSACTION`, el movimiento lleva la descripción «lunch» y `message` sale en español

#### Scenario: Mensaje en español de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un mensaje en español con el que el modelo llama `crear_movimiento` con la descripción «almuerzo» y su cuenta «Efectivo»
- **THEN** la respuesta es `CREATE_TRANSACTION`, el movimiento lleva la descripción «almuerzo», y `message` sale en inglés y nombra la cuenta «Efectivo» tal cual

#### Scenario: La aclaración se completa en otro idioma
- **WHEN** un usuario con idioma `en` recibe la aclaración de que falta la cuenta y responde en español con la cuenta que faltaba
- **THEN** la respuesta es `CREATE_TRANSACTION` con el gasto que se había entendido, en esa cuenta, y `message` sale en inglés

#### Scenario: Cambiar de idioma con una aclaración pendiente
- **WHEN** un usuario recibe una aclaración en español, cambia su idioma a `en` y responde con la cuenta que faltaba
- **THEN** la respuesta es `CREATE_TRANSACTION` con el gasto que se había entendido y `message` sale en inglés

## MODIFIED Requirements

### Requirement: Lo que falta para el total del recibo
Para cada valor de `recibo` entre las llamadas a `crear_movimiento` de un mensaje, si alguna de esas
llamadas trae un `total_recibo` válido (un número mayor que cero con las reglas del monto del alta) y
la suma de sus `monto` es menor, el asistente SHALL agregar al grupo, después del último movimiento de
ese recibo, un gasto con la descripción «Otros» (en inglés, «Other», si el idioma del usuario es
`en`) por la diferencia, con la cuenta y la fecha de la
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

#### Scenario: El «Otros» de un usuario en inglés
- **WHEN** un usuario con idioma `en` envía un recibo cuyos productos suman menos que su `total_recibo`
- **THEN** el gasto de la diferencia lleva la descripción «Other»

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

