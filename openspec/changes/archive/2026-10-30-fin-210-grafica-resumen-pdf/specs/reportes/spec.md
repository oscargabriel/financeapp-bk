# Spec Delta

## ADDED Requirements

### Requirement: Gráfica de ingresos y gastos del resumen general
El PDF del resumen general SHALL traer, entre el encabezado y el resumen por categoría, una gráfica de
líneas con dos series, ingresos y gastos, en la moneda base. Cada punto SHALL sumar los movimientos que
entran en el resumen y caen en su periodo, con el día cortado en la zona del usuario, de modo que la
suma de cada serie sea el total de ingresos o de gastos del encabezado.

#### Scenario: Mes en curso del escenario
- **WHEN** el usuario del escenario pide el resumen del mes en curso
- **THEN** la gráfica va antes de los bloques de categorías y sus series suman 5.300.000 de ingresos y 1.905.500 de gastos

#### Scenario: Movimiento de la noche en la zona del usuario
- **WHEN** un usuario en `America/Bogota` tiene un gasto el `2026-10-05T23:30-05:00` (en UTC ya es el día 6) y pide el resumen de octubre
- **THEN** el gasto suma en el punto del 5 de octubre

#### Scenario: Transferencias y programados fuera de la gráfica
- **WHEN** el rango tiene una transferencia y un gasto programado
- **THEN** ninguno de los dos suma en ningún punto

### Requirement: Periodos de la gráfica del resumen general
La gráfica SHALL tener un punto por día si el rango tiene hasta 62 días, uno por semana de lunes a
domingo si no pasa de un año (hasta el día anterior al mismo día del año siguiente) y uno por mes
calendario si es mayor. Todo periodo del rango SHALL tener su punto, en cero si no tiene movimientos, y
los de los bordes SHALL contar solo los días dentro del rango.

#### Scenario: Rango de 62 días
- **WHEN** el usuario pide el resumen de `2026-10-01` a `2026-12-01`
- **THEN** la gráfica tiene 62 puntos, uno por día

#### Scenario: Rango de 63 días
- **WHEN** el usuario pide el resumen de `2026-10-01` a `2026-12-02`
- **THEN** la gráfica tiene un punto por semana

#### Scenario: Semanas con bordes parciales
- **WHEN** el usuario pide el resumen de `2026-10-01` (jueves) a `2026-12-31` (jueves)
- **THEN** la gráfica tiene 14 puntos: el primero suma del 1 al 4 de octubre, los siguientes de lunes a domingo y el último del 28 al 31 de diciembre

#### Scenario: Un año exacto
- **WHEN** el usuario pide el resumen de `2026-01-01` a `2026-12-31`
- **THEN** la gráfica tiene un punto por semana

#### Scenario: Un año y un día
- **WHEN** el usuario pide el resumen de `2026-01-01` a `2027-01-01`
- **THEN** la gráfica tiene 13 puntos, uno por mes, y el último suma solo el 1 de enero de 2027

#### Scenario: Meses con bordes parciales
- **WHEN** el usuario pide el resumen de `2026-01-15` a `2027-03-10`
- **THEN** la gráfica tiene 15 puntos: el primero suma del 15 al 31 de enero de 2026 y el último del 1 al 10 de marzo de 2027

#### Scenario: Periodo sin movimientos
- **WHEN** el rango es de octubre y no hay movimientos el 10 de octubre
- **THEN** el punto del 10 de octubre vale cero en las dos series

#### Scenario: Rango de un día
- **WHEN** el usuario pide el resumen de `2026-10-05` a `2026-10-05`
- **THEN** la respuesta es 200 con el PDF y la gráfica tiene un punto por serie

### Requirement: Rótulos de la gráfica del resumen general
El eje X SHALL rotular como máximo 8 puntos, a intervalos iguales desde el primero, con la fecha del
primer día del periodo dentro del rango: `dd/MM` en español y `MM/dd` en inglés por día y por semana,
con `/yy` si el rango cruza de año, y el mes abreviado con el año por mes. La leyenda, el nombre de
cada eje y los números del eje Y SHALL salir en el idioma y el formato de montos del usuario.

#### Scenario: Muchos puntos
- **WHEN** la gráfica tiene 62 puntos
- **THEN** el eje X rotula 8 puntos, uno de cada 8 desde el primero, y las fechas no se pisan

#### Scenario: Pocos puntos
- **WHEN** la gráfica tiene 5 puntos
- **THEN** el eje X rotula los 5

#### Scenario: Rango que cruza de año
- **WHEN** el usuario en español pide el resumen de `2026-12-15` a `2027-01-15`
- **THEN** el primer rótulo es `15/12/26`

#### Scenario: Usuario en español
- **WHEN** un usuario con idioma `es` y moneda base `COP` pide el resumen de octubre de 2026
- **THEN** la leyenda dice `Ingresos` y `Gastos`, el eje X se llama `Día`, el eje Y se llama `COP` con números como `1.500.000`, y el primer rótulo es `01/10`

#### Scenario: Usuario en inglés
- **WHEN** un usuario con idioma `en` y moneda base `COP` pide el resumen de octubre de 2026
- **THEN** la leyenda dice `Income` y `Expenses`, el eje X se llama `Day`, el eje Y se llama `COP` con números como `1,500,000`, y el primer rótulo es `10/01`

#### Scenario: Rótulos por mes
- **WHEN** el rango pasa de un año
- **THEN** cada rótulo es el mes abreviado con su año en el idioma del usuario y el eje X se llama `Mes` o `Month`

## MODIFIED Requirements

### Requirement: Rango sin ingresos ni gastos en el resumen general
Un rango sin ingresos ni gastos que entren SHALL responder 200 con el PDF: encabezado con totales en
cero, la gráfica con todos sus puntos en cero y un aviso de que el rango no tiene movimientos en lugar
del resumen por categoría y el detalle.

#### Scenario: Rango vacío
- **WHEN** el usuario pide el resumen de un rango sin movimientos
- **THEN** la respuesta es 200 con el PDF, que muestra totales en cero, la gráfica en cero y el aviso, sin tablas

#### Scenario: Rango con solo transferencias
- **WHEN** el rango solo tiene transferencias
- **THEN** la respuesta es 200 con el PDF y el aviso
