## ADDED Requirements

### Requirement: Preguntar ante un registro repetido sobre un grupo corregido
Con un grupo recordado, si el modelo responde con alguna corrección que cambia un dato, el asistente
SHALL interpretar el mensaje otra vez, sin el grupo ni la aclaración pendiente, antes de escribir. Si
entonces registra gastos cuya descripción coincide cada una con la de un pendiente del grupo, la
respuesta SHALL ser `NEEDS_CLARIFICATION` preguntando si los registra como nuevos, sin escribir nada. Si
no, la respuesta original SHALL atenderse como siempre.

#### Scenario: El registro repetido pregunta
- **WHEN** con un grupo de «almuerzo» y «zapatos» y el 2 corregido a 5.000, el modelo responde con grupo una corrección que devuelve el 2 a 300.000, y sin grupo registra «Almuerzo» y «zapatos»
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con la pregunta, sin `group`, y los dos pendientes siguen con sus datos, el 2 en 5.000

#### Scenario: Con una confirmación tampoco escribe
- **WHEN** el modelo responde con grupo correcciones que cambian algo y una confirmación de todo el grupo, y sin grupo registra los mismos gastos
- **THEN** la respuesta es la pregunta y los dos gastos siguen pendientes con sus datos

#### Scenario: Una corrección real se aplica
- **WHEN** con un grupo de dos gastos el modelo corrige el monto del 2, y sin grupo no registra
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección y el modelo se consulta dos veces

#### Scenario: Una corrección que sin el grupo se lee como otro gasto se aplica
- **WHEN** el modelo corrige el monto del 2, y sin grupo registra un gasto cuya descripción no es la de ningún pendiente del grupo
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección

#### Scenario: Un alta que coincide solo en parte se aplica como corrección
- **WHEN** sin grupo el modelo registra «almuerzo» y «taxi», y el grupo es de «almuerzo» y «zapatos»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección

#### Scenario: Si la segunda lectura falla, se corrige
- **WHEN** el modelo corrige el 2 y la segunda lectura falla
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección, no un 502

#### Scenario: La segunda lectura no recibe la aclaración
- **WHEN** tras la pregunta del registro repetido el modelo corrige el 2 y el asistente lo interpreta otra vez
- **THEN** la petición al modelo no trae la sección de la aclaración ni la del grupo

#### Scenario: Una corrección real con confirmación
- **WHEN** el modelo corrige el 1 y confirma el 2, y sin grupo no registra
- **THEN** el 1 se corrige y el 2 se confirma, como siempre

#### Scenario: Solo confirmaciones o descartes no se reinterpretan
- **WHEN** con un grupo recordado el modelo solo confirma o descarta
- **THEN** se atiende como siempre, con una sola consulta al modelo

#### Scenario: Una corrección que no cambia nada sigue siendo un alta
- **WHEN** las correcciones no cambian ningún dato, o alguna llega vacía, y sin grupo el modelo registra
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo nuevo, como en *Repetir un registro sin cambios con el grupo recordado*, sin preguntar y con dos consultas al modelo como máximo

#### Scenario: La pregunta de un solo gasto
- **WHEN** la segunda lectura registra un solo gasto que coincide con el grupo
- **THEN** la pregunta habla de ese gasto en singular

#### Scenario: Una corrección rechazada no pregunta
- **WHEN** el modelo corrige el 1 a una categoría que el usuario no tiene y el 2 a otro monto
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con el motivo y el modelo se consulta una sola vez

### Requirement: La respuesta a la pregunta del registro repetido
La pregunta SHALL guardarse como la aclaración de un alta, con los gastos que entendió la segunda
interpretación, y el grupo SHALL seguir recordado con su plazo renovado. Si el usuario responde que los
registre, también si el modelo lo lee como una confirmación, SHALL registrarse un grupo nuevo y el
anterior SHALL seguir pendiente sin cambios. Si en cambio
pide una corrección por número, SHALL aplicarse sobre el grupo recordado y la conversación SHALL
olvidarse.

#### Scenario: Responde que los registre
- **WHEN** tras la pregunta el usuario responde «sí, regístralos»
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, el grupo anterior sigue con el 2 en 5.000, y una corrección siguiente actúa sobre el grupo nuevo

#### Scenario: Una confirmación responde que sí
- **WHEN** tras la pregunta el modelo responde al mensaje del usuario solo con una confirmación
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo nuevo de los gastos de la pregunta, y ningún movimiento del grupo anterior queda confirmado

#### Scenario: Responde con una corrección
- **WHEN** tras la pregunta el usuario responde «el 2 por 300.000»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` sobre el grupo recordado con el 2 en 300.000, no se registra ningún gasto y el usuario queda sin conversación en ese canal

#### Scenario: Lo que recibe el modelo tras la pregunta
- **WHEN** el usuario responde la pregunta
- **THEN** la instrucción del modelo trae la sección de la aclaración con los gastos entendidos y la pregunta, y la sección del grupo recordado

#### Scenario: El registro repetido con el modelo real
- **WHEN** con Gemini, tras «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard» y «el 2 por 5.000», el usuario manda otra vez el registro y después «sí, regístralos»
- **THEN** en 10 de 10 corridas la primera respuesta es la pregunta o un alta, nunca una corrección ni una confirmación del grupo anterior; tras la pregunta, la segunda es `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, y el anterior sigue pendiente con el 2 en 5.000

#### Scenario: Las correcciones explícitas con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos, el usuario dice «el 2 por 5.000», «el 2 por 300.000», «el 1 en Salud» o, con dos gastos en la Mastercard, «a 3 cuotas»
- **THEN** en 10 de 10 corridas la respuesta es `UPDATE_TRANSACTIONS` con la corrección pedida, sin pregunta

### Requirement: Repetir un registro sin cambios con el grupo recordado
Con un grupo recordado, si la respuesta del modelo a un mensaje de texto solo trae correcciones que no
cambian nada, el asistente SHALL interpretar el mismo mensaje otra vez sin el grupo. Si entonces el
modelo registra, SHALL atenderse como un alta y el grupo anterior SHALL seguir pendiente sin cambios.
Si no, la respuesta SHALL ser la aclaración que pide qué cambiar.

#### Scenario: El registro repetido es un alta
- **WHEN** con un grupo recordado, el modelo responde con grupo una corrección sin cambios y sin grupo dos gastos
- **THEN** la respuesta es `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, y los pendientes del grupo anterior siguen con sus datos

#### Scenario: El grupo recordado pasa a ser el nuevo
- **WHEN** tras ese registro el usuario corrige el 1
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con el `group.id` del registro repetido

#### Scenario: La segunda interpretación no recibe el grupo
- **WHEN** el asistente interpreta el mensaje otra vez
- **THEN** la petición al modelo no trae la sección del grupo ni ofrece `corregir_movimiento`, `confirmar_movimientos` ni `descartar_movimientos`

#### Scenario: Sin grupo tampoco registra
- **WHEN** con un grupo recordado, el modelo responde una corrección sin cambios con grupo y sin él
- **THEN** la respuesta es `NEEDS_CLARIFICATION` pidiendo qué cambiar, nada se escribe y el grupo sigue recordado con su plazo renovado

#### Scenario: Una corrección que cambia algo no se atiende como alta sin preguntar
- **WHEN** con un grupo recordado, el modelo llama `corregir_movimiento` con un dato distinto del pendiente
- **THEN** la decide *Preguntar ante un registro repetido sobre un grupo corregido*: se corrige, o se pregunta si sin el grupo el modelo registra

#### Scenario: Una corrección rechazada no se reinterpreta
- **WHEN** con un grupo recordado, el modelo corrige el 1 a una categoría que el usuario no tiene
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con el motivo y el modelo se consulta una sola vez

#### Scenario: El registro repetido con el modelo real
- **WHEN** con Gemini, tras «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard» y «a 3 cuotas», el usuario manda otra vez «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard»
- **THEN** en 10 de 10 corridas la respuesta es `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, y el anterior sigue pendiente con sus 3 cuotas

#### Scenario: Las correcciones explícitas con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos, el usuario dice «el 2 por 5.000» o, con dos gastos en la Mastercard, «a 3 cuotas»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección pedida

## MODIFIED Requirements

### Requirement: Cuándo se olvida el grupo
El grupo recordado SHALL olvidarse cuando ya no le queda ningún pendiente del usuario, con un alta
nueva por ese canal (registre o pida aclaración) y cuando pasan 10 minutos, o el plazo de
`ASISTENTE_CONVERSACION_VENCE`, desde la última respuesta sobre él: el registro, o una corrección, una
confirmación, un descarte o la pregunta del registro repetido, aplicados o no. Una consulta, un
`UNSUPPORTED` o una falla del modelo SHALL NOT olvidarlo ni contar como respuesta sobre él.

#### Scenario: Una consulta no lo olvida
- **WHEN** tras registrar el usuario pide su saldo y después «el 1 en Mercado»
- **THEN** la respuesta a la consulta es `GET_BALANCE` y la corrección es `UPDATE_TRANSACTIONS` sobre el grupo registrado

#### Scenario: Un alta nueva lo reemplaza
- **WHEN** tras registrar un grupo de dos gastos el usuario registra otro gasto y después pide corregir «el 2»
- **THEN** la corrección es `NEEDS_CLARIFICATION` porque el grupo nuevo no tiene movimiento 2, y el gasto 2 del grupo anterior no cambia

#### Scenario: Un alta que pide aclaración lo olvida
- **WHEN** tras registrar el usuario manda un gasto sin cuenta y después pide corregir «el 1»
- **THEN** la corrección es `NEEDS_CLARIFICATION` porque no hay grupo recordado

#### Scenario: La pregunta del registro repetido no lo olvida
- **WHEN** tras la pregunta del registro repetido el usuario pide corregir «el 1»
- **THEN** la corrección es `UPDATE_TRANSACTIONS` sobre el grupo recordado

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

## REMOVED Requirements

### Requirement: Repetir un registro con el grupo recordado
**Reason**: Su escenario «Una corrección que cambia algo no se reinterpreta» dejó de ser cierto: desde
FIN-277, una corrección que cambia algo también se interpreta otra vez sin el grupo.
**Migration**: Sus demás escenarios siguen, sin cambios, en «Repetir un registro sin cambios con el grupo
recordado». La corrección que cambia algo está en «Preguntar ante un registro repetido sobre un grupo
corregido».
