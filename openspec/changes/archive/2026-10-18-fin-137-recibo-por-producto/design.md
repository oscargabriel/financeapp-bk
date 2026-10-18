# Design

## Context

El asistente traduce cada `functionCall` de Gemini a `AssistantDecision.CrearMovimiento` con
`FuncionesDelAsistente`, que comparten Gemini y el stub. `AssistantUseCase.crear` resuelve todas las
llamadas (todo o nada, con «Movimiento i:» en la aclaración) y las registra en un grupo. La
conversación de una aclaración (FIN-136) guarda en `jsonb` la lista de `CrearMovimiento` que mandó el
modelo, y el stub la completa con `completar <json>` pasando por `FuncionesDelAsistente.argumentos`.

## Goals / Non-Goals

Goals: un movimiento por producto, y un grupo que suma el total del recibo cuando el total se ve.

Non-Goals: que el back entienda el recibo (agrupar líneas, repartir descuentos); guardar el recibo.

## Decisions

### 1. El «Otros» lo calcula el back

El modelo manda por producto `recibo`, `total_recibo` y `categoria_recibo`, y el caso de uso suma y
agrega la diferencia.

Descartado: pedirle a Gemini que sume y emita él mismo el «Otros». Un modelo lite suma mal listas
largas, y el criterio «el grupo suma el total» quedaría verificado solo por la corrida manual contra
Gemini. Con el cálculo en el back, la regla se prueba en JUnit y en Bruno con el stub, y lo único que
depende del modelo es leer bien cada línea.

### 2. Tres argumentos opcionales en `crear_movimiento`, no una función nueva

Descartado: una función `registrar_recibo` con un arreglo de productos. Pide un tipo nuevo de
`AssistantDecision`, otra forma de guardar la conversación, otro camino en el stub, y un esquema
anidado que el modelo lite llena peor. Con argumentos sueltos, el producto sigue siendo una llamada
como cualquier otra: la resolución por nombre, la aclaración con su índice, el grupo y la
conversación funcionan sin cambios.

El precio es redundancia: `total_recibo` y `categoria_recibo` viajan repetidos en cada producto. El
back toma el primero que traiga cada uno; si el modelo los manda distintos entre productos del mismo
recibo, gana el primero.

### 3. El «Otros» se agrega a las llamadas, antes de resolver

`crear` expande la lista de llamadas con un `CrearMovimiento` «Otros» por recibo, armado con los
textos de la primera llamada del recibo (cuenta, fecha) y la categoría del recibo, y después resuelve
la lista expandida con el bucle de hoy. Así el «Otros» se valida igual que un producto, y una
categoría del recibo que no existe da la aclaración con su posición («Movimiento 3:»).

La suma usa los `monto` parseados con la regla del alta. Si alguno del recibo no es válido, no se
agrega nada: la resolución va a pedir aclarar ese monto de todos modos.

`recordar` sigue guardando `decision.movimientos()`, la lista del modelo, sin el «Otros»: al
completar la aclaración el modelo repite los productos y el «Otros» se calcula de nuevo, una sola
vez.

Descartado: agregar el «Otros» después de resolver, sobre los `Resuelto`. Obligaría a resolver la
categoría del recibo aparte y a numerar su aclaración a mano.

### 4. Lo que lleva el «Otros»

Tipo `EXPENSE`, descripción «Otros», la cuenta y la fecha de la primera llamada del recibo, y la
categoría del primer `categoria_recibo` del recibo, o la de su primera llamada si ninguno lo trae (un
modelo que omite el argumento no debería dejar el grupo sin registrar). Va justo después del último
producto de su recibo, para que la lista se lea por comprobante.

### 5. Un total inválido es un total que no se ve

`total_recibo` 0, negativo, con más decimales de los permitidos o que no es un número se ignora en
vez de pedir aclaración: el usuario no escribió ese dato y no sabría qué responder, y la regla del
epic para el total que no se ve es registrar los productos tal como se leyeron.

### 6. Constructor sin los datos del recibo

`CrearMovimiento` pasa de 7 a 10 componentes. Un constructor secundario con los 7 de antes deja los
tres nuevos en `null`: es «un movimiento que no sale de un recibo», el caso de todas las llamadas de
hoy, y evita tocar sin necesidad las ~24 construcciones de los tests.

### 7. Las conversaciones guardadas antes del despliegue

`AsistenteConversacionR2dbcAdapter` lee `movements` con Jackson sobre el record: una fila escrita
antes del cambio no trae las tres claves y se lee con ellas en `null`. Una conversación vence a los
10 minutos, así que la ventana es corta y no hace falta migrar nada.

## Risks / Trade-offs

- **Gemini manda `recibo` en un gasto dictado** → ese gasto contaría para un total que no le
  corresponde. La instrucción limita los argumentos a productos leídos de una imagen; la corrida
  manual con texto lo vigila.
- **Un recibo largo genera muchos movimientos** → el mensaje de respuesta crece. El bot ya recorta a
  4096 caracteres (FIN-61), y el chat web muestra la lista completa.
- **El modelo lee mal un precio y la suma pasa del total** → se registra tal cual, sin «Otros»; el
  usuario lo corrige antes de confirmar. Es la regla del epic.
