## ADDED Requirements

### Requirement: Repetir un registro con el grupo recordado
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

#### Scenario: Una corrección que cambia algo no se reinterpreta
- **WHEN** con un grupo recordado, el modelo llama `corregir_movimiento` con un dato distinto del pendiente
- **THEN** se corrige como siempre y el modelo se consulta una sola vez

#### Scenario: Una corrección rechazada no se reinterpreta
- **WHEN** con un grupo recordado, el modelo corrige el 1 a una categoría que el usuario no tiene
- **THEN** la respuesta es `NEEDS_CLARIFICATION` con el motivo y el modelo se consulta una sola vez

#### Scenario: El registro repetido con el modelo real
- **WHEN** con Gemini, tras «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard» y «a 3 cuotas», el usuario manda otra vez «almuerzo 20 mil y zapatos 300 mil, los dos con la Mastercard»
- **THEN** en 10 de 10 corridas la respuesta es `CREATE_TRANSACTION` con un grupo nuevo de dos gastos, y el anterior sigue pendiente con sus 3 cuotas

#### Scenario: Las correcciones explícitas con el modelo real
- **WHEN** con Gemini, tras registrar dos gastos, el usuario dice «el 2 por 5.000» o, con dos gastos en la Mastercard, «a 3 cuotas»
- **THEN** la respuesta es `UPDATE_TRANSACTIONS` con la corrección pedida
