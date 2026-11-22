# Spec Delta

## MODIFIED Requirements

### Requirement: Mensaje al asistente
`POST /api/assistant/messages` SHALL recibir `{"data": "<texto>"}` en JSON, o un `multipart/form-data`
con uno o varios archivos, cada uno en una parte `file`, y un texto opcional en la parte `data`, y
responder 200 con `intent`, `message`, y los campos `group`, `report` y `balance`, de los que solo
SHALL venir el que corresponde al `intent` y los demás en `null`. El texto que el modelo escriba
SHALL NOT aparecer en la respuesta: `message` sale de textos fijos del back.

#### Scenario: Respuesta sin función
- **WHEN** el modelo responde solo texto, sin llamar ninguna función
- **THEN** la respuesta es 200 con `"intent": "UNSUPPORTED"`, un `message` que lista lo que el asistente sabe hacer, y `group`, `report` y `balance` en `null`

#### Scenario: Función desconocida
- **WHEN** el modelo llama una función que no es `crear_movimiento`, `corregir_movimiento`, `consultar_movimientos` ni `consultar_saldo`
- **THEN** la respuesta es 200 con `"intent": "UNSUPPORTED"` y no se crea ni se consulta nada

#### Scenario: Ya no hay transaction
- **WHEN** el asistente responde cualquier `intent`
- **THEN** la respuesta no trae el campo `transaction`

#### Scenario: Multipart con un archivo y un texto
- **WHEN** se envía un `multipart/form-data` con una imagen PNG en `file` y en `data` un texto con el que el modelo llama `crear_movimiento`
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y el `group` de lo registrado, igual que con ese texto en JSON

#### Scenario: Multipart solo con texto
- **WHEN** se envía un `multipart/form-data` con `data` y sin `file`
- **THEN** la respuesta es la misma que con ese texto en JSON

#### Scenario: Multipart con varias imágenes, un audio y un texto
- **WHEN** se envía un `multipart/form-data` con tres imágenes PNG y un audio OGG, cada uno en su parte `file`, y en `data` un texto con el que el modelo no llama ninguna función
- **THEN** la respuesta es 200 con `"intent": "UNSUPPORTED"`, igual que con ese texto en JSON

## ADDED Requirements

### Requirement: El grupo que registró el asistente se recuerda
Tras un `CREATE_TRANSACTION`, el asistente SHALL recordar ese grupo para ese usuario y ese canal (chat
web o bot): su id y los ids de sus movimientos en el orden de la lista del registro. Cada usuario y
canal SHALL tener a lo sumo un grupo recordado. SHALL NOT guardar el texto, las imágenes ni el audio del
usuario. El grupo de un canal SHALL NOT llegar al modelo con un mensaje del otro canal ni de otro usuario.

#### Scenario: Tras registrar en el chat web
- **WHEN** el asistente registra dos gastos por `POST /api/assistant/messages`
- **THEN** el mensaje siguiente del usuario por el chat web llega al modelo con esos dos pendientes, numerados 1 y 2

#### Scenario: Tras completar una aclaración
- **WHEN** la respuesta a una aclaración registra el gasto
- **THEN** queda recordado el grupo de ese gasto

#### Scenario: Otro canal no lo ve
- **WHEN** el usuario tiene un grupo recordado en el bot y escribe por el chat web
- **THEN** el mensaje del chat web llega al modelo sin ese grupo, y el bot lo sigue teniendo

#### Scenario: Otro usuario no lo ve
- **WHEN** un usuario tiene un grupo recordado en el chat web y otro usuario escribe por el chat web
- **THEN** el mensaje del segundo usuario llega al modelo sin grupo

### Requirement: Cuándo se olvida el grupo
El grupo recordado SHALL olvidarse cuando ya no le queda ningún pendiente del usuario, con un alta
nueva por ese canal (registre o pida aclaración) y cuando pasan 10 minutos, o el plazo de
`ASISTENTE_CONVERSACION_VENCE`, desde la última respuesta sobre él: el registro o una corrección,
aplicada o no. Una consulta, un `UNSUPPORTED` o una falla del modelo SHALL NOT olvidarlo ni contar como
respuesta sobre él.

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

#### Scenario: A los 10 minutos
- **WHEN** el usuario pide corregir 10 minutos o más después del registro, sin otra respuesta sobre el grupo en medio, con el plazo por defecto
- **THEN** el mensaje llega al modelo sin grupo y la corrección es `NEEDS_CLARIFICATION`

#### Scenario: Una corrección renueva el plazo
- **WHEN** el usuario corrige a los 8 minutos del registro y vuelve a corregir 8 minutos después
- **THEN** la segunda corrección también se aplica

### Requirement: Corregir un pendiente del grupo por número
Con un grupo recordado, el usuario SHALL poder cambiar por su número la cuenta, la categoría, el monto,
la descripción, la fecha o las cuotas de un pendiente del grupo, con las reglas de `PATCH
/api/transactions/{id}`. La cuenta y la categoría se resuelven por nombre como en el alta. La respuesta
SHALL ser `UPDATE_TRANSACTIONS` con `group`: su `id` y en `transactions` lo que sigue pendiente, en el
orden del registro, cada uno con su `number`, o `[]`.

#### Scenario: La categoría
- **WHEN** tras registrar dos gastos el usuario dice «el 1 en Mercado»
- **THEN** la respuesta es 200 con `"intent": "UPDATE_TRANSACTIONS"`, el `group.id` del registro, los dos pendientes con `number` 1 y 2, el 1 con `category` «Mercado», y `report` y `balance` en `null`

#### Scenario: El monto
- **WHEN** el usuario dice «el 2 por 5.000»
- **THEN** el pendiente 2 queda con `amount` 5000 y sigue `PENDING`, sin mover saldos

#### Scenario: La cuenta
- **WHEN** el usuario dice «el 1 a la Nequi» y tiene la cuenta Nequi
- **THEN** el pendiente 1 queda en Nequi

#### Scenario: La fecha
- **WHEN** el usuario dice «el 2 con fecha de ayer»
- **THEN** el pendiente 2 queda con `occurredAt` a las 12:00 de ayer

#### Scenario: La descripción
- **WHEN** el usuario dice «el 1 se llama Bloqueador»
- **THEN** el pendiente 1 queda con `description` «Bloqueador»

#### Scenario: Varias correcciones en un mensaje
- **WHEN** el usuario dice «el 1 en Mercado y el 2 por 5.000»
- **THEN** se aplican las dos y `message` nombra los movimientos 1 y 2

#### Scenario: Sin número con un solo pendiente
- **WHEN** el grupo tiene un solo pendiente y el usuario dice «cámbiale la descripción a Bloqueador»
- **THEN** se corrige ese pendiente

#### Scenario: Lo corregido se ve en Pendientes
- **WHEN** tras corregir la categoría del 1 se pide `GET /api/transactions/pending`
- **THEN** ese pendiente trae la categoría nueva

#### Scenario: Sin token
- **WHEN** se pide una corrección por `POST /api/assistant/messages` sin token o con la credencial Basic
- **THEN** la respuesta es 401 `UNAUTHENTICATED` en `authorization` y nada cambia

### Requirement: Cuotas al corregir
Al corregir, las cuotas SHALL ser un entero de 1 a 48: con un número aplican a ese pendiente, y sin
número a todos los gastos pendientes del grupo en tarjeta de crédito. 1 SHALL devolver el gasto a una
cuota (`plannedInstallmentCount` `null`). Las reglas de las cuotas de un pendiente se miran como en el
`PATCH`.

#### Scenario: Un gasto a 3 cuotas
- **WHEN** el grupo tiene un gasto en la Visa y otro en Efectivo, y el usuario dice «el 1 a 3 cuotas»
- **THEN** el 1 queda con `plannedInstallmentCount` 3 y el 2 no cambia

#### Scenario: A 3 cuotas sin número
- **WHEN** el grupo tiene dos gastos en tarjetas de crédito con días de corte y pago y uno en Efectivo, y el usuario dice «a 3 cuotas»
- **THEN** los dos de tarjeta quedan con 3 cuotas y el de Efectivo no cambia

#### Scenario: De vuelta a una cuota
- **WHEN** el 1 tiene 3 cuotas y el usuario dice «el 1 a una cuota»
- **THEN** el 1 queda con `plannedInstallmentCount` `null`

#### Scenario: Sin número y sin tarjetas
- **WHEN** ningún pendiente del grupo es un gasto en tarjeta de crédito y el usuario dice «a 3 cuotas»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que ningún gasto pendiente es de tarjeta, y nada cambia

### Requirement: Los números del grupo no cambian
El `number` de cada pendiente SHALL ser su posición en la lista del registro, también después de que
otro del grupo se confirme o se descarte por botón o desde la web. Nombrar un número que no está
pendiente en el grupo SHALL ser `NEEDS_CLARIFICATION` con los números que siguen pendientes, sin cambiar
nada.

#### Scenario: Uno confirmado desde la web
- **WHEN** de un grupo de dos se confirma el 1 con `POST /api/transactions/{id}/approve` y el usuario dice «el 2 por 5.000»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con un solo pendiente, con `number` 2

#### Scenario: Nombrar el confirmado
- **WHEN** el 1 ya se confirmó y el usuario dice «el 1 en Mercado»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que el 1 ya no está pendiente y que sigue pendiente el 2, y el movimiento confirmado no cambia

#### Scenario: Un número que no existe
- **WHEN** el grupo tiene dos pendientes y el usuario dice «el 5 en Mercado»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` y nada cambia

### Requirement: Una corrección que no se puede aplicar
Una corrección que no se puede aplicar SHALL ser `NEEDS_CLARIFICATION` con el motivo, precedido por el
número del movimiento si es de uno solo. SHALL NOT cambiar nada, tampoco las otras correcciones del mismo
mensaje, y el grupo SHALL seguir recordado. Sin grupo recordado, o sin número con varios pendientes y
sin ser solo de cuotas, también. Un dato igual al que ya tiene el pendiente no cuenta como cambio.

#### Scenario: Una categoría que no tiene
- **WHEN** el usuario dice «el 1 en Joyas» y no tiene esa categoría
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con «Movimiento 1:» y sus categorías, y el 1 no cambia

#### Scenario: Cuotas que no se pueden aplicar
- **WHEN** el grupo tiene un gasto en la Visa y otro en una tarjeta sin días de corte y pago, y el usuario dice «a 3 cuotas»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con el motivo del movimiento 2, y ninguno de los dos queda con cuotas

#### Scenario: Cuotas fuera de rango
- **WHEN** el usuario dice «el 1 a 60 cuotas»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con el rango de 1 a 48 y nada cambia

#### Scenario: Sin número con varios pendientes
- **WHEN** el grupo tiene dos pendientes y el usuario dice «cámbiale la descripción a Bloqueador»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` pidiendo el número, con los que siguen pendientes

#### Scenario: Sin grupo
- **WHEN** el usuario no tiene grupo recordado en el canal y el modelo llama `corregir_movimiento`
- **THEN** la respuesta es `NEEDS_CLARIFICATION` diciendo que no hay movimientos recientes que corregir y que se corrigen en Pendientes de la web

#### Scenario: El grupo sigue tras la aclaración
- **WHEN** tras «el 1 en Joyas» el usuario dice «el 1 en Mercado»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con el 1 en Mercado

#### Scenario: Una corrección que no cambia nada
- **WHEN** el 1 está en Salud y el modelo llama `corregir_movimiento` con `numero` 1 y `categoria` «Salud»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` pidiendo qué cambiar, y no se escribe nada

#### Scenario: Solo cambia una parte
- **WHEN** el 1 está en Salud y el modelo llama `corregir_movimiento` con `numero` 1, `categoria` «Salud» y `monto` 5000
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con el 1 en 5000, y el mensaje nombra solo los números que cambiaron

#### Scenario: Registrar y corregir en el mismo mensaje
- **WHEN** el modelo llama `crear_movimiento` y `corregir_movimiento` en la misma respuesta
- **THEN** solo se registra, como cuando un mensaje pide registrar y consultar

### Requirement: Lo que recibe el modelo con un grupo recordado
Con un grupo recordado y vigente, la instrucción del modelo SHALL incluir sus pendientes con su número,
tipo, monto con moneda, cuenta, categoría, descripción, fecha y cuotas, sin ids ni saldos, y la regla de
llamar `corregir_movimiento` con el número y solo lo que cambia. `corregir_movimiento` SHALL ofrecerse
solo con esa sección. Un mensaje con imágenes o audio SHALL NOT recibir el grupo. Lo recordado SHALL NOT
aparecer en los logs.

#### Scenario: La instrucción con un grupo
- **WHEN** el asistente arma la instrucción para un mensaje con un grupo recordado
- **THEN** trae cada pendiente con su número y sus datos, y las reglas de corregir

#### Scenario: La instrucción sin grupo
- **WHEN** el asistente arma la instrucción para un mensaje sin grupo recordado
- **THEN** no trae la sección del grupo ni ofrece `corregir_movimiento`

#### Scenario: Una foto con un grupo recordado
- **WHEN** con un grupo recordado y vigente, el usuario manda la foto de un recibo
- **THEN** la instrucción no trae la sección del grupo ni ofrece `corregir_movimiento`; si el modelo no registra nada, el grupo sigue recordado para el siguiente mensaje

#### Scenario: El mismo recibo otra vez con el modelo real
- **WHEN** con Gemini, tras registrar la foto de un recibo en la Mastercard, el usuario manda la misma foto otra vez
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo nuevo, y el anterior no cambia

#### Scenario: Corregir con el modelo real
- **WHEN** con Gemini, tras registrar la foto de un recibo con dos productos en la Mastercard, el usuario dice «el 1 en Salud y a 3 cuotas»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con el 1 en Salud y 3 cuotas, y el 2 sin cambios

#### Scenario: Cuotas sin número con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos en la Mastercard, el usuario dice «a 3 cuotas»
- **THEN** los dos quedan con 3 cuotas
