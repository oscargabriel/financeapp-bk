## MODIFIED Requirements

### Requirement: Detalle del resumen general
El detalle SHALL listar ingresos y gastos juntos, del más reciente al más antiguo, con fecha en la
zona del usuario, tipo, descripción, categoría, cuenta y monto en la moneda base. Cuando la moneda de
la cuenta es otra que la base, SHALL agregar el monto en la moneda de la cuenta con su código.

El título del detalle SHALL quedar en la misma página que los encabezados de sus columnas y su
primera fila: si debajo del título no caben los dos, los tres pasan juntos a la página siguiente.
Cuando el detalle sigue en otra página, sus encabezados SHALL repetirse al comienzo de ella sin el
título.

#### Scenario: Gasto en la moneda base
- **WHEN** el rango tiene un gasto de 50.000 COP en una cuenta en COP y la moneda base es `COP`
- **THEN** su fila muestra 50.000 COP y ningún monto en otra moneda

#### Scenario: Gasto en una cuenta en dólares
- **WHEN** el rango tiene un gasto de 10 USD en una cuenta en USD y la moneda base es `COP`
- **THEN** su fila muestra el monto en COP con la tasa de su fecha y además 10 USD

#### Scenario: Gasto de una cuenta borrada
- **WHEN** una cuenta con un gasto del rango fue borrada
- **THEN** la fila muestra el nombre que tenía la cuenta

#### Scenario: Orden del detalle
- **WHEN** el rango tiene un ingreso del día 5 y un gasto del día 10
- **THEN** el gasto sale antes que el ingreso

#### Scenario: Título del detalle al pie de una página
- **WHEN** las tablas de categorías terminan tan cerca del pie de la página que debajo del título del detalle no caben sus encabezados y su primera fila
- **THEN** el título, los encabezados y la primera fila salen juntos en la página siguiente, y ninguno queda al pie de la anterior

#### Scenario: Detalle de varias páginas
- **WHEN** el detalle ocupa más de una página
- **THEN** cada página después de la primera empieza con los encabezados de las columnas, y el título del detalle aparece una sola vez en todo el PDF
