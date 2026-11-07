## ADDED Requirements

### Requirement: Confirmar o descartar pendientes del grupo por número
Con un grupo recordado, el usuario SHALL poder confirmar o descartar por su número pendientes del grupo,
o todos los que siguen pendientes menos los que nombre. Confirmar SHALL tener el efecto de `POST
/api/transactions/{id}/approve` y descartar, el de `/reject`. La respuesta SHALL ser
`UPDATE_TRANSACTIONS` con lo que sigue pendiente, en el orden del registro y con su `number`, o `[]`, y
`message` SHALL decir qué se guardó, qué se descartó y qué sigue pendiente.

#### Scenario: Confirmar dos de tres
- **WHEN** tras registrar tres gastos en Efectivo el usuario dice «confirma el 1 y el 3»
- **THEN** la respuesta es 200 con `"intent": "UPDATE_TRANSACTIONS"`, el `group.id` del registro y solo el pendiente 2, con `number` 2; el 1 y el 3 quedan `CONFIRMED` y mueven el saldo de Efectivo; `message` dice que guardó el 1 y el 3 y que sigue pendiente el 2

#### Scenario: Todos menos uno
- **WHEN** tras registrar tres gastos el usuario dice «guarda todos menos el 2»
- **THEN** el 1 y el 3 quedan `CONFIRMED` y la respuesta trae solo el 2

#### Scenario: Descartar uno
- **WHEN** tras registrar tres gastos el usuario dice «descarta el 2»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con el 1 y el 3, el 2 ya no sale en `GET /api/transactions/pending` y ningún saldo cambia

#### Scenario: Un pendiente con cuotas
- **WHEN** el 1 es un gasto pendiente en la Visa a 3 cuotas y el usuario dice «confirma el 1»
- **THEN** nace una compra en cuotas de 3 con el monto del 1 como total, y el 1 pasa a ser su cuota 1, como al aprobarlo desde la web

#### Scenario: Confirmar todo
- **WHEN** el usuario dice «confirma todos» y los pendientes del grupo se pueden aprobar
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con `group.transactions` `[]` y `message` dice que no queda nada pendiente del registro

#### Scenario: Descartar todo
- **WHEN** el usuario dice «descarta todos»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con `group.transactions` `[]` y ninguno de esos pendientes sale en `GET /api/transactions/pending`

#### Scenario: Sin token
- **WHEN** se pide confirmar por `POST /api/assistant/messages` sin token o con la credencial Basic
- **THEN** la respuesta es 401 `UNAUTHENTICATED` en `authorization` y nada cambia

### Requirement: Lo que no se puede confirmar sigue pendiente
Confirmar SHALL guardar los que se pueden y dejar pendientes los demás, como `POST
/api/transactions/pending/approve`, con el saldo validado en el orden del registro. `message` SHALL
nombrar por su número cada uno que no se guardó, con su motivo. La respuesta SHALL ser
`UPDATE_TRANSACTIONS` aunque no se guarde ninguno.

#### Scenario: Saldo insuficiente
- **WHEN** el grupo tiene dos gastos en Efectivo que caben en su saldo y un tercero que no, y el usuario dice «confirma todos»
- **THEN** el 1 y el 2 quedan `CONFIRMED`, el 3 sigue pendiente y es el único de `group.transactions`, y `message` dice que no pudo guardar el 3 por saldo insuficiente

#### Scenario: Una cuenta desactivada
- **WHEN** la cuenta del 2 se desactivó después del registro y el usuario dice «confirma el 1 y el 2»
- **THEN** el 1 queda `CONFIRMED` y el 2 sigue pendiente, y `message` dice que su cuenta está desactivada

#### Scenario: Una categoría borrada
- **WHEN** la categoría del 1 se borró después del registro y el usuario dice «confirma el 1»
- **THEN** el 1 sigue pendiente, la respuesta es `UPDATE_TRANSACTIONS` con él, y `message` dice que su categoría ya no existe

### Requirement: Corregir y confirmar en un mismo mensaje
Un mensaje SHALL poder corregir, descartar y confirmar pendientes del grupo a la vez: primero se corrige,
después se descarta y al final se confirma, con lo corregido ya aplicado. Si una corrección o un descarte
no se puede aplicar, la respuesta SHALL ser la aclaración de esa corrección o de ese descarte y nada
SHALL cambiar, tampoco lo que se iba a confirmar.

#### Scenario: Corregir y confirmar todos
- **WHEN** tras registrar dos gastos el usuario dice «el 2 en Mercado y confirma todos»
- **THEN** los dos quedan `CONFIRMED`, el 2 en Mercado, y la respuesta es `UPDATE_TRANSACTIONS` con `[]` y un `message` que dice que corrigió el 2 y guardó el 1 y el 2

#### Scenario: Una corrección que no se puede aplicar
- **WHEN** el usuario dice «el 2 en Joyas y confirma todos» y no tiene esa categoría
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con «Movimiento 2:» y sus categorías, y ninguno se confirma

#### Scenario: Confirmar uno y descartar otro
- **WHEN** tras registrar tres gastos el usuario dice «confirma el 1 y descarta el 2»
- **THEN** el 1 queda `CONFIRMED`, el 2 se borra y la respuesta trae solo el 3

### Requirement: Confirmar o descartar sin poder hacerlo
SHALL ser `NEEDS_CLARIFICATION`, sin cambiar nada y con el grupo todavía recordado: nombrar un número que
no está pendiente en el grupo, el mismo número para descartar y para confirmar o corregir, una elección que no deja
ningún pendiente, o no tener grupo recordado. Si en el mismo mensaje el modelo registra, SHALL ganar el
registro, como con la corrección.

#### Scenario: Un número ya confirmado
- **WHEN** el 1 ya se confirmó y el usuario dice «confirma el 1 y el 2»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que el 1 ya no está pendiente y cuáles siguen, y el 2 sigue pendiente

#### Scenario: Un número que no existe
- **WHEN** el grupo tiene dos pendientes y el usuario dice «descarta el 5»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` y nada cambia

#### Scenario: El mismo número para las dos cosas
- **WHEN** el usuario dice «confirma el 2 y descarta el 2»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que el 2 no puede descartarse y a la vez corregirse o confirmarse, y nada cambia

#### Scenario: Corregir y descartar el mismo número
- **WHEN** el usuario dice «el 2 en Mercado y descarta el 2»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que el 2 no puede descartarse y a la vez corregirse o confirmarse, y nada cambia

#### Scenario: Nada que confirmar
- **WHEN** el grupo tiene un solo pendiente, el 1, y el usuario dice «guarda todos menos el 1»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con los números que siguen pendientes, y nada cambia

#### Scenario: Sin grupo
- **WHEN** el usuario no tiene grupo recordado en el canal y el modelo llama `confirmar_movimientos`
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que no hay movimientos recientes por confirmar o descartar y que están en Pendientes de la web

#### Scenario: Registrar y confirmar en el mismo mensaje
- **WHEN** el modelo llama `crear_movimiento` y `confirmar_movimientos` en la misma respuesta
- **THEN** solo se registra, y el grupo anterior no cambia

#### Scenario: Un descarte que llega tarde
- **WHEN** entre la lectura del grupo y el descarte otra petición confirma o descarta ese pendiente
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que algo cambió mientras respondía, y no se aplica nada del mensaje

### Requirement: Lo que recibe el modelo para confirmar o descartar
`confirmar_movimientos` y `descartar_movimientos` SHALL ofrecerse solo con la sección del grupo
recordado, como `corregir_movimiento`, y esa sección SHALL traer la regla de llamarlas con los números o
con los que quedan fuera. Un mensaje con imágenes o audio SHALL NOT ofrecerlas.

#### Scenario: La instrucción con un grupo
- **WHEN** el asistente arma la petición al modelo para un mensaje de texto con un grupo recordado
- **THEN** declara `confirmar_movimientos` y `descartar_movimientos`, y la sección del grupo dice cómo llamarlas

#### Scenario: Sin grupo o con una foto
- **WHEN** el mensaje no tiene grupo recordado, o trae una imagen o un audio
- **THEN** la petición no declara `confirmar_movimientos` ni `descartar_movimientos`

#### Scenario: Confirmar con el modelo real
- **WHEN** con Gemini, tras registrar tres gastos, el usuario dice «confirma el 1 y el 3»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con solo el 2 pendiente

#### Scenario: Todos menos uno con el modelo real
- **WHEN** con Gemini, tras registrar tres gastos, el usuario dice «guarda todos menos el 2»
- **THEN** el 1 y el 3 quedan confirmados y sigue pendiente el 2

#### Scenario: Descartar con el modelo real
- **WHEN** con Gemini, tras registrar tres gastos, el usuario dice «descarta el 2»
- **THEN** el 2 se descarta y siguen pendientes el 1 y el 3

#### Scenario: Corregir y confirmar con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos, el usuario dice «el 2 en Mercado y confirma todos»
- **THEN** los dos quedan confirmados, el 2 en Mercado, y la respuesta trae `[]`

## MODIFIED Requirements

### Requirement: Cuándo se olvida el grupo
El grupo recordado SHALL olvidarse cuando ya no le queda ningún pendiente del usuario, con un alta
nueva por ese canal (registre o pida aclaración) y cuando pasan 10 minutos, o el plazo de
`ASISTENTE_CONVERSACION_VENCE`, desde la última respuesta sobre él: el registro, o una corrección, una
confirmación o un descarte, aplicados o no. Una consulta, un `UNSUPPORTED` o una falla del modelo SHALL
NOT olvidarlo ni contar como respuesta sobre él.

#### Scenario: Una consulta no lo olvida
- **WHEN** tras registrar el usuario pide su saldo y después «el 1 en Mercado»
- **THEN** la respuesta a la consulta es `GET_BALANCE` y la corrección es `UPDATE_TRANSACTIONS` sobre el grupo registrado

#### Scenario: Un alta nueva lo reemplaza
- **WHEN** tras registrar un grupo de dos gastos el usuario registra otro gasto y después pide corregir «el 2»
- **THEN** la corrección es `NEEDS_CLARIFICATION` porque el grupo nuevo no tiene movimiento 2, y el gasto 2 del grupo anterior no cambia

#### Scenario: Un alta que pide aclaración lo olvida
- **WHEN** tras registrar el usuario manda un gasto sin cuenta y después pide corregir «el 1»
- **THEN** la corrección es `NEEDS_CLARIFICATION` porque no hay grupo recordado

#### Scenario: Sin pendientes
- **WHEN** el usuario confirma todo el grupo con su botón o desde la web y después pide corregir «el 1»
- **THEN** la corrección es `NEEDS_CLARIFICATION` porque no hay grupo recordado

#### Scenario: Confirmar lo último que quedaba
- **WHEN** el usuario confirma por número lo último que quedaba pendiente del grupo y después dice «descarta el 1»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` porque no hay grupo recordado

#### Scenario: A los 10 minutos
- **WHEN** el usuario pide corregir 10 minutos o más después del registro, sin otra respuesta sobre el grupo en medio, con el plazo por defecto
- **THEN** el mensaje llega al modelo sin grupo y la corrección es `NEEDS_CLARIFICATION`

#### Scenario: Una corrección renueva el plazo
- **WHEN** el usuario corrige a los 8 minutos del registro y vuelve a corregir 8 minutos después
- **THEN** la segunda corrección también se aplica

#### Scenario: Confirmar una parte renueva el plazo
- **WHEN** el usuario confirma el 1 a los 8 minutos del registro y 8 minutos después dice «confirma el 2»
- **THEN** el 2 también se confirma
