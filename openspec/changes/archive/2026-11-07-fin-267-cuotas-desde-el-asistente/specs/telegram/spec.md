## MODIFIED Requirements

### Requirement: Lo registrado se muestra con Confirmar y Descartar
Cuando el asistente registra, el bot SHALL enviar cada movimiento con el número que le dio el
asistente, su tipo, cuenta (y cuenta destino en una transferencia), categoría, monto con moneda, la
línea «Cuotas: N» si tiene más de una, descripción y fecha en la zona del usuario, seguido de «Si no
los confirmas aquí, quedan en Pendientes de la web.», con dos botones, «Confirmar» y «Descartar»,
que actúan sobre todo el grupo.

#### Scenario: Un gasto registrado
- **WHEN** el asistente registra un gasto de 45000 COP en Billetera, categoría Mercado, descripción
  «Almuerzo», hoy
- **THEN** el bot envía «Registré 1 movimiento sin confirmar:» y el gasto con esos datos, la fecha de
  hoy como `dd/mm/aaaa` y el monto como `45.000 COP`
- **AND** el mensaje lleva los botones Confirmar y Descartar del grupo

#### Scenario: Dos movimientos en un mensaje
- **WHEN** el asistente registra dos gastos de un mismo mensaje
- **THEN** el bot envía «Registré 2 movimientos sin confirmar:», los dos numerados con el número que
  les dio el asistente, y un solo par de botones para los dos

#### Scenario: Lo que no se confirma en el chat
- **WHEN** el asistente registra un gasto y Ana no toca ningún botón
- **THEN** el gasto sigue en `GET /api/transactions/pending` y se puede confirmar desde la web

#### Scenario: Un gasto a 3 cuotas
- **WHEN** el asistente registra un gasto de 300000 COP en la Mastercard con 3 cuotas y otro sin
  cuotas
- **THEN** el primero lleva la línea «Cuotas: 3» después del monto, y el segundo no lleva línea de
  cuotas

#### Scenario: Las cuotas en inglés
- **WHEN** el usuario vinculado tiene el idioma `en` y el asistente registra un gasto con 3 cuotas
- **THEN** el gasto lleva la línea «Installments: 3»
