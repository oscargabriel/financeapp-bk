## MODIFIED Requirements

### Requirement: Una corrección se muestra con lo que sigue pendiente
Cuando el asistente corrige, confirma o descarta pendientes del grupo, el bot SHALL enviar el `message`
del asistente y cada movimiento que sigue pendiente en el formato del registro, con el número que le dio
el asistente, y cerrar con «Si no los confirmas aquí, quedan en Pendientes de la web.», con los botones
Confirmar y Descartar del grupo. Si no queda ninguno pendiente, SHALL enviar solo el `message`, sin
botones.

#### Scenario: Corregir la categoría del 1
- **WHEN** Ana tiene un grupo de dos gastos registrado por el bot y escribe «el 1 en Mercado»
- **THEN** el bot envía el `message` de la corrección, los dos gastos numerados 1 y 2 con el 1 en Mercado, y los botones Confirmar y Descartar del grupo

#### Scenario: Lo corregido queda pendiente
- **WHEN** Ana corrige por el bot el monto del 1 a 50000
- **THEN** `GET /api/transactions/pending` trae ese gasto con `amount` 50000 y origen `TELEGRAM`

#### Scenario: Uno ya confirmado no se renumera
- **WHEN** del grupo de dos se confirmó el 1 desde la web y Ana corrige el 2
- **THEN** el bot muestra solo el 2, con el número 2

#### Scenario: Los botones del registro tras corregir
- **WHEN** tras corregir el 1 Ana toca Confirmar en el mensaje del registro
- **THEN** se confirma lo que sigue pendiente del grupo, con la corrección aplicada

#### Scenario: Una corrección que no se puede aplicar
- **WHEN** Ana escribe «el 1 en Joyas» y no tiene esa categoría
- **THEN** el bot envía la aclaración del asistente sin botones y nada cambia

#### Scenario: Confirmar una parte
- **WHEN** Ana tiene un grupo de dos gastos registrado por el bot y escribe «confirma el 1»
- **THEN** el bot envía el `message` del asistente y solo el gasto 2, con el número 2, y los botones Confirmar y Descartar del grupo; `GET /api/transactions/pending` ya no trae el 1

#### Scenario: Los botones del registro tras confirmar una parte
- **WHEN** tras confirmar el 1 por texto Ana toca Confirmar en el mensaje del registro
- **THEN** se confirma el 2, lo único que sigue pendiente del grupo

#### Scenario: Ya no queda nada pendiente
- **WHEN** Ana escribe «confirma todos» y los dos se aprueban
- **THEN** el bot envía solo el `message` del asistente, sin movimientos ni botones
