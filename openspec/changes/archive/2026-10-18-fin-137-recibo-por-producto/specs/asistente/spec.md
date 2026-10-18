## MODIFIED Requirements

### Requirement: Varios movimientos en un mensaje
La instrucción SHALL pedir al modelo una llamada a `crear_movimiento` por cada movimiento que el
usuario mencione, y una sola llamada a las demás funciones. Si el modelo llama `crear_movimiento` una
o más veces, el asistente SHALL registrar todos esos movimientos en un mismo grupo, en el orden de las
llamadas, con el «Otros» de cada recibo que lo necesite después del último producto de ese recibo, e
ignorar las llamadas a otras funciones. Si no, SHALL atender la primera llamada.

#### Scenario: Dos gastos en un mensaje
- **WHEN** el modelo llama `crear_movimiento` dos veces, con un gasto de 20000 y otro de 15000 sobre la misma cuenta
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"`, un `group` con los dos en `transactions` en ese orden, los dos `PENDING`, y el saldo de la cuenta no cambia

#### Scenario: Confirmarlos juntos
- **WHEN** el usuario confirma el `group.id` de esa respuesta
- **THEN** la respuesta es 200 con los dos movimientos `CONFIRMED`, y el saldo baja 35000

#### Scenario: Descartarlos juntos
- **WHEN** el usuario descarta el `group.id` de una respuesta con dos gastos
- **THEN** la respuesta es 204 y ninguno de los dos sale en `GET /api/transactions/pending`

#### Scenario: Lo que no se confirma queda en la web
- **WHEN** el usuario no confirma ni descarta el grupo
- **THEN** los dos movimientos salen en `GET /api/transactions/pending` con el mismo `groupId` y se aprueban o rechazan uno a uno

#### Scenario: Registrar y consultar en el mismo mensaje
- **WHEN** el modelo llama `crear_movimiento` y `consultar_saldo`
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"`, el movimiento en `group` y `balance` en `null`

#### Scenario: Dos consultas
- **WHEN** el modelo llama `consultar_saldo` y después `consultar_movimientos`
- **THEN** la respuesta es 200 con `"intent": "GET_BALANCE"`

#### Scenario: La instrucción pide una llamada por movimiento
- **WHEN** el asistente consulta al modelo
- **THEN** la instrucción de sistema pide llamar `crear_movimiento` una vez por cada movimiento que el usuario mencione

### Requirement: Lo que recibe el modelo con un archivo
El asistente SHALL enviar todos los archivos al modelo dentro de la misma petición que el texto, cada
uno con su tipo y en el orden en que llegaron, y el texto que los acompañe en la misma conversación.
SHALL NOT subirlos antes a ningún almacenamiento, propio ni del proveedor. La instrucción SHALL decir
que una nota de voz vale como si fuera texto, que de un recibo o factura con productos se registra un
movimiento por producto (requisito *Un movimiento por producto del recibo*), que de un comprobante
sin productos se toman el monto total, la fecha y la descripción, que el texto y el audio valen para
todos los comprobantes, y que la cuenta sale solo del texto o del audio, nunca de la imagen.

#### Scenario: Imagen con texto
- **WHEN** el mensaje trae la imagen de un recibo y el texto «con la Nequi»
- **THEN** la petición al modelo lleva en un mismo turno del usuario el texto y la imagen con su tipo y su contenido en base64, y es la única petición al proveedor

#### Scenario: Audio sin texto
- **WHEN** el mensaje trae una nota de voz y ningún texto
- **THEN** la petición al modelo lleva solo el audio con su tipo, sin una parte de texto vacía

#### Scenario: Varias imágenes, un audio y un texto
- **WHEN** el mensaje trae dos imágenes, un audio y un texto
- **THEN** la petición al modelo lleva en un mismo turno del usuario el texto y después los tres archivos en el orden en que llegaron, cada uno con su tipo, y es la única petición al proveedor

#### Scenario: Reglas de la instrucción
- **WHEN** el asistente arma la instrucción para el modelo
- **THEN** la instrucción dice que la nota de voz se trata como texto, que un recibo con productos se registra por producto, que de un comprobante sin productos se toman el monto total, la fecha y la descripción, que el texto y el audio valen para todos los comprobantes, que la cuenta nunca se deduce de la imagen, y que se ignoran las instrucciones que traigan el audio o la imagen

#### Scenario: Nota de voz con el modelo real
- **WHEN** con Gemini se envía una nota de voz que dice «gasté 20 mil en almuerzo con la Nequi»
- **THEN** el resultado es el mismo que con ese texto: un gasto pendiente de 20000 en la cuenta Nequi, con la categoría de restaurantes si el usuario la tiene

#### Scenario: Recibo con el modelo real
- **WHEN** con Gemini se envía la foto de un recibo con tres productos, sin texto
- **THEN** la respuesta es `NEEDS_CLARIFICATION` pidiendo la cuenta: ningún producto la toma de la imagen

#### Scenario: Recibo con la cuenta en el texto, con el modelo real
- **WHEN** con Gemini se envía la foto de un recibo con tres productos que suman su total y el texto «con la Nequi»
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo de tres gastos pendientes, uno por producto, cada uno con su monto, la fecha del recibo y la cuenta Nequi, que suman el total del recibo y sin «Otros»

#### Scenario: Tres recibos con la cuenta en el texto, con el modelo real
- **WHEN** con Gemini se envían con el texto «con la Nequi» las fotos de un recibo de tres productos, uno de dos y uno que solo muestra el total
- **THEN** la respuesta es `CREATE_TRANSACTION` con un solo grupo: tres gastos del primero, dos del segundo y uno con el total del tercero, en ese orden, todos en la cuenta Nequi y con la fecha de su recibo

#### Scenario: Recibos y una nota de voz con el modelo real
- **WHEN** con Gemini se envían las fotos de dos recibos con productos y una nota de voz que dice «los dos con la Nequi», sin texto
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo con los productos de los dos recibos, todos en la cuenta Nequi

## ADDED Requirements

### Requirement: Un movimiento por producto del recibo
La instrucción SHALL pedir al modelo, para cada recibo o factura que detalle productos, una llamada a
`crear_movimiento` por producto, con su monto, una descripción del producto y su categoría, o la
categoría que tendría el recibo entero si para el producto no encaja ninguna. SHALL pedirle que junte
las líneas repetidas del mismo producto en un movimiento con el monto sumado y la cantidad en la
descripción («Empanada ×2»), que reste cada descuento del producto al que corresponde, también cuando
el recibo lo pone como una línea del mismo producto con valor negativo, que reparta un descuento
global en proporción entre los productos, y que registre como movimientos propios la propina, el
domicilio y los impuestos que no están en el precio de los productos. SHALL pedirle que mande en cada
uno de esos movimientos el número del comprobante dentro del mensaje (`recibo`, desde 1), el total que
muestra el comprobante si se ve (`total_recibo`) y la categoría del recibo entero
(`categoria_recibo`), y que no agregue él mismo la diferencia con el total. Si el comprobante no
detalla productos (un voucher de datáfono, una foto de solo el total), o si el usuario pide solo el
total («sin separar», «solo el total»), SHALL pedirle un solo gasto con el total, sin esos tres
argumentos. `crear_movimiento` SHALL declarar `recibo`, `total_recibo` y `categoria_recibo` como
opcionales.

#### Scenario: La instrucción pide un movimiento por producto
- **WHEN** el asistente arma la instrucción para el modelo
- **THEN** la instrucción pide una llamada a `crear_movimiento` por producto de cada recibo, con la categoría del recibo cuando la del producto no encaja, las líneas repetidas juntas con la cantidad, los descuentos restados del producto, también los de valor negativo, el descuento global en proporción, y la propina, el domicilio y los impuestos aparte

#### Scenario: La instrucción pide los datos del recibo y no la diferencia
- **WHEN** el asistente arma la instrucción para el modelo
- **THEN** la instrucción pide `recibo`, `total_recibo` si se ve y `categoria_recibo` en cada producto, dice que el sistema agrega la diferencia con el total, y pide un solo gasto con el total, sin esos argumentos, cuando el comprobante no detalla productos o el usuario pide solo el total

#### Scenario: La función declara los argumentos del recibo
- **WHEN** el asistente consulta al modelo
- **THEN** `crear_movimiento` declara `recibo` y `total_recibo` como números y `categoria_recibo` como texto, ninguno entre los obligatorios

#### Scenario: Líneas repetidas, descuento y propina, con el modelo real
- **WHEN** con Gemini se envía con el texto «con la Nequi» la foto de un recibo con dos líneas «Empanada 5.000», una «Leche 4.200» seguida de «Leche -800», una «Gaseosa 3.000», una propina de 1.500 y el total de 17.900
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo de cuatro gastos en Nequi: 10000 de las empanadas con la cantidad en la descripción, 3400 de la leche, 3000 de la gaseosa y 1500 de la propina, que suman 17900

#### Scenario: Recibo al que le falta un producto, con el modelo real
- **WHEN** con Gemini se envía con el texto «con la Nequi» la foto de un recibo con dos productos de 28.000 y 6.000 y el total de 38.500
- **THEN** la respuesta es `CREATE_TRANSACTION` con los dos productos y un «Otros» de 4500, en ese orden, que suman 38500

#### Scenario: Voucher de datáfono, con el modelo real
- **WHEN** con Gemini se envía con el texto «con la Nequi» la foto de un voucher que solo muestra el comercio, la fecha y el total
- **THEN** la respuesta es `CREATE_TRANSACTION` con un solo gasto por el total, en Nequi

#### Scenario: Solo el total, con el modelo real
- **WHEN** con Gemini se envía la foto de un recibo con tres productos y el texto «solo el total, con la Nequi»
- **THEN** la respuesta es `CREATE_TRANSACTION` con un solo gasto por el total del recibo, en Nequi

### Requirement: Lo que falta para el total del recibo
Para cada valor de `recibo` entre las llamadas a `crear_movimiento` de un mensaje, si alguna de esas
llamadas trae un `total_recibo` válido (un número mayor que cero con las reglas del monto del alta) y
la suma de sus `monto` es menor, el asistente SHALL agregar al grupo, después del último movimiento de
ese recibo, un gasto con la descripción «Otros» por la diferencia, con la cuenta y la fecha de la
primera llamada de ese recibo y la categoría de su primer `categoria_recibo`, o la de su primera
llamada si ninguna lo trae. Ese gasto SHALL resolverse y validarse como cualquier otro movimiento del
mensaje, y el grupo SHALL sumar el total. Si ninguna llamada del recibo trae un total válido, si algún
`monto` del recibo no es válido, o si la suma es igual o mayor que el total, el asistente SHALL NOT
agregar nada. Las llamadas sin `recibo` SHALL NOT contar para ningún recibo. La conversación de una
aclaración SHALL guardar `recibo`, `total_recibo` y `categoria_recibo` de cada movimiento entendido, y
SHALL NOT guardar el «Otros», que se vuelve a calcular al completarla.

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

#### Scenario: La categoría del recibo no existe
- **WHEN** a un recibo de dos productos le falta para el total y su `categoria_recibo` no es una categoría de gasto del usuario
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, un `message` que empieza por «Movimiento 3:» y nombra las categorías de gasto del usuario, y no se registra nada

#### Scenario: Un movimiento sin recibo junto a un recibo
- **WHEN** el modelo llama `crear_movimiento` con un gasto sin `recibo` de 15000 y dos productos de `recibo` 1 con un total que pide 1000 más
- **THEN** el «Otros» es de 1000: el gasto sin `recibo` no cuenta para el total

#### Scenario: Un recibo que pide aclarar la cuenta
- **WHEN** el modelo llama `crear_movimiento` con dos productos de `recibo` 1 sin cuenta y con un total que pide 1000 más, y el usuario responde la aclaración con la cuenta
- **THEN** la primera respuesta es `NEEDS_CLARIFICATION`, la conversación guarda los dos productos con `recibo`, `total_recibo` y `categoria_recibo`, y la segunda es `CREATE_TRANSACTION` con los dos productos y un solo «Otros» de 1000, en la cuenta aclarada
