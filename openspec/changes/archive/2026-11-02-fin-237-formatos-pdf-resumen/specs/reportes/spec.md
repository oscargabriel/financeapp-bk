# Spec Delta

## ADDED Requirements

### Requirement: Formatos del resumen general
Las fechas del rango y del detalle SHALL salir en el formato de fecha del usuario, y los montos, los
porcentajes y la cantidad de movimientos en su formato de números. Los formatos SHALL leerse del perfil
en cada petición, sin depender del idioma ni del token. El contrato del endpoint no cambia.

#### Scenario: Idioma y formatos cruzados en inglés
- **WHEN** un usuario con idioma `en`, `dateFormat` `dmy` y `numberFormat` `dot-comma` pide el resumen de octubre de 2026
- **THEN** los rótulos salen en inglés, el rango es `01/10/2026 – 31/10/2026`, el detalle trae fechas como `15/10/2026`, los montos son como `1.200.500,75 COP` y los porcentajes como `96,7%`

#### Scenario: Idioma y formatos cruzados en español
- **WHEN** un usuario con idioma `es`, `dateFormat` `mdy` y `numberFormat` `comma-dot` pide el resumen de octubre de 2026
- **THEN** los rótulos salen en español, el rango es `10/01/2026 – 10/31/2026`, el detalle trae fechas como `10/15/2026`, los montos son como `1,200,500.75 COP` y los porcentajes como `96.7%`

#### Scenario: Formato iso
- **WHEN** un usuario con `dateFormat` `iso` pide el resumen de octubre de 2026
- **THEN** el rango es `2026-10-01 – 2026-10-31` y el detalle trae fechas como `2026-10-15`

#### Scenario: Formato dmy-text en español
- **WHEN** un usuario con idioma `es` y `dateFormat` `dmy-text` pide el resumen de octubre de 2026
- **THEN** el rango es `01/oct/2026 – 31/oct/2026` y el detalle trae fechas como `15/oct/2026`

#### Scenario: Formato dmy-text en inglés
- **WHEN** un usuario con idioma `en` y `dateFormat` `dmy-text` pide el resumen de octubre de 2026
- **THEN** el rango es `01/Oct/2026 – 31/Oct/2026` y el detalle trae fechas como `15/Oct/2026`

#### Scenario: La fecha más ancha cabe en su columna
- **WHEN** el detalle trae una fecha como `28/sept/2026` o `28/may/2026`
- **THEN** la fecha ocupa una sola línea y no se pega a la columna del tipo

#### Scenario: Un cambio de formato se ve en el siguiente PDF
- **WHEN** el usuario cambia `dateFormat` con `PATCH /api/users/me` y vuelve a pedir el resumen con el mismo token
- **THEN** el PDF sale con el formato nuevo

## MODIFIED Requirements

### Requirement: Rótulos de la gráfica del resumen general
El eje X SHALL rotular como máximo 8 puntos, a intervalos iguales desde el primero, con la fecha del
primer día del periodo dentro del rango: `MM/dd` con el formato de fecha `mdy` y `dd/MM` con los demás,
por día y por semana, con `/yy` si el rango cruza de año, y el mes abreviado con el año por mes, en el
idioma del usuario. La leyenda y el nombre de cada eje SHALL salir en el idioma del usuario, y los
números del eje Y en su formato de números.

#### Scenario: Muchos puntos
- **WHEN** la gráfica tiene 62 puntos
- **THEN** el eje X rotula 8 puntos, uno de cada 8 desde el primero, y las fechas no se pisan

#### Scenario: Pocos puntos
- **WHEN** la gráfica tiene 5 puntos
- **THEN** el eje X rotula los 5

#### Scenario: Rango que cruza de año
- **WHEN** un usuario con `dateFormat` `dmy` pide el resumen de `2026-12-15` a `2027-01-15`
- **THEN** el primer rótulo es `15/12/26`

#### Scenario: Usuario en español
- **WHEN** un usuario con idioma `es`, `dateFormat` `dmy`, `numberFormat` `dot-comma` y moneda base `COP` pide el resumen de octubre de 2026
- **THEN** la leyenda dice `Ingresos` y `Gastos`, el eje X se llama `Día`, el eje Y se llama `COP` con números como `1.500.000`, y el primer rótulo es `01/10`

#### Scenario: Usuario en inglés
- **WHEN** un usuario con idioma `en`, `dateFormat` `mdy`, `numberFormat` `comma-dot` y moneda base `COP` pide el resumen de octubre de 2026
- **THEN** la leyenda dice `Income` y `Expenses`, el eje X se llama `Day`, el eje Y se llama `COP` con números como `1,500,000`, y el primer rótulo es `10/01`

#### Scenario: Usuario en inglés con formatos cruzados
- **WHEN** un usuario con idioma `en`, `dateFormat` `dmy`, `numberFormat` `dot-comma` y moneda base `COP` pide el resumen de octubre de 2026
- **THEN** la leyenda dice `Income` y `Expenses`, el eje X se llama `Day`, el eje Y tiene números como `1.500.000`, y el primer rótulo es `01/10`

#### Scenario: Rótulos de día con iso y dmy-text
- **WHEN** un usuario con `dateFormat` `iso` o `dmy-text` pide el resumen de octubre de 2026
- **THEN** el primer rótulo es `01/10`

#### Scenario: Rótulos por mes
- **WHEN** el rango pasa de un año
- **THEN** cada rótulo es el mes abreviado con su año en el idioma del usuario, con cualquier formato de fecha, y el eje X se llama `Mes` o `Month`

### Requirement: Idioma del resumen general
Los textos del PDF, el nombre del archivo y los rótulos de mes de la gráfica SHALL salir en el idioma
del usuario. Los nombres de categorías y cuentas y las descripciones SHALL salir tal como están
guardados.

#### Scenario: Usuario en español
- **WHEN** un usuario con idioma `es` pide el resumen de octubre de 2026
- **THEN** los rótulos salen en español y el archivo se llama `resumen-2026-10-01-2026-10-31.pdf`, con cualquier formato de fecha y de números

#### Scenario: Usuario en inglés
- **WHEN** un usuario con idioma `en` pide el resumen de octubre de 2026
- **THEN** los rótulos salen en inglés y el archivo se llama `summary-2026-10-01-2026-10-31.pdf`, con cualquier formato de fecha y de números
