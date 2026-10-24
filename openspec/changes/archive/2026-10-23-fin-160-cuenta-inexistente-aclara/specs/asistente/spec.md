## ADDED Requirements

### Requirement: La cuenta que nombró el usuario
`crear_movimiento` SHALL llevar `cuenta_dicha`, las palabras con que el usuario nombró la cuenta, y
en una `TRANSFER` `cuenta_destino_dicha`. El asistente SHALL aceptar la cuenta elegida por el modelo
solo si lo dicho la nombra; si no, o si lo dicho falta, SHALL responder 200 con
`"intent": "NEEDS_CLARIFICATION"` y las cuentas del usuario, sin crear nada. El «Otros» de un recibo
SHALL tomar lo dicho de su primer producto.

#### Scenario: La cuenta elegida no es la que nombró el usuario
- **WHEN** el modelo llama `crear_movimiento` con `cuenta` «Efectivo», una cuenta del usuario, y `cuenta_dicha` «visa gold»
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, el `message` nombra «visa gold» y las cuentas del usuario, `group` es `null` y `GET /api/transactions/pending` no cambia

#### Scenario: Sin lo dicho, la cuenta falta
- **WHEN** el modelo llama `crear_movimiento` con `cuenta` «Efectivo» y sin `cuenta_dicha`
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, el `message` dice que falta la cuenta y nombra las del usuario, y no se crea nada

#### Scenario: Cuenta vacía con lo dicho
- **WHEN** el modelo llama `crear_movimiento` con `cuenta` vacía y `cuenta_dicha` «visa gold»
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y el `message` dice que no encontró la cuenta «visa gold», no que falta

#### Scenario: La cuenta destino que nombró el usuario
- **WHEN** el modelo llama `crear_movimiento` con `tipo` `TRANSFER`, `cuenta` y `cuenta_dicha` «Efectivo», `cuenta_destino` «Ahorros» y `cuenta_destino_dicha` «nequi»
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, el `message` nombra «nequi» y no se crea nada

#### Scenario: El Otros del recibo
- **WHEN** el modelo llama `crear_movimiento` con dos productos de un recibo cuya suma no llega al `total_recibo`, los dos con `cuenta` «Efectivo» y `cuenta_dicha` «efectivo»
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y tres movimientos en «Efectivo», el último «Otros»

#### Scenario: La respuesta a la aclaración trae lo dicho
- **WHEN** el asistente pidió la cuenta, y el modelo vuelve a llamar `crear_movimiento` con el mismo movimiento, `cuenta` «Efectivo» y `cuenta_dicha` «efectivo»
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y el movimiento en «Efectivo»

#### Scenario: La instrucción prohíbe traducir la cuenta
- **WHEN** el asistente arma la llamada al modelo
- **THEN** la instrucción pide copiar en `cuenta_dicha` las palabras del usuario sin traducirlas ni completarlas, y dice que una cuenta de la lista solo vale si es la que el usuario nombró; la declaración de `crear_movimiento` trae `cuenta_dicha` en `required` y `cuenta_destino_dicha`

#### Scenario: Una cuenta que el usuario no tiene, con el modelo real
- **WHEN** con Gemini real, `dev@financeapp.local`, que no tiene una cuenta «Visa Gold», envía «Gaste 20mil en la sex Shop con visa gold»
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"` y la lista de sus cuentas, y no se registra nada

### Requirement: Cuándo lo dicho nombra una cuenta
Lo dicho SHALL nombrar una cuenta si, sin mayúsculas ni tildes, es igual a su nombre. Si no es igual
a ninguna, SHALL nombrarla cuando, quitadas las palabras vacías (artículos, posesivos y
preposiciones como `la`, `mi`, `de`, `con`), sus palabras están todas en el nombre o las del nombre
están todas en lo dicho, y ninguna otra cuenta activa del usuario cumple lo mismo. Si lo dicho cumple
con varias, el asistente SHALL pedir aclaración por ambigüedad.

#### Scenario: Lo dicho sin tildes ni mayúsculas
- **WHEN** el modelo llama `crear_movimiento` con `cuenta` «Efectivo» y `cuenta_dicha` «efectivo»
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y el movimiento en «Efectivo»

#### Scenario: Lo dicho es parte del nombre
- **WHEN** el usuario tiene «Ahorros» y «Ahorros USD», y el modelo llama `crear_movimiento` con `cuenta` «Ahorros USD» y `cuenta_dicha` «la de usd»
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y el movimiento en «Ahorros USD»

#### Scenario: Lo dicho coincide exacto con una y es parte de otra
- **WHEN** el usuario tiene «Ahorros» y «Ahorros USD», y el modelo llama `crear_movimiento` con `cuenta` «Ahorros» y `cuenta_dicha` «ahorros»
- **THEN** la respuesta es 200 con `"intent": "CREATE_TRANSACTION"` y el movimiento en «Ahorros»

#### Scenario: Lo dicho nombra a varias
- **WHEN** el usuario tiene «Bancolombia Nómina» y «CDT Bancolombia», y el modelo llama `crear_movimiento` con `cuenta` «Bancolombia Nómina» y `cuenta_dicha` «bancolombia»
- **THEN** la respuesta es 200 con `"intent": "NEEDS_CLARIFICATION"`, el `message` dice que hay varias opciones para «bancolombia» y no se crea nada
