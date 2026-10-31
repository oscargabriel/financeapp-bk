## ADDED Requirements

### Requirement: Encabezado sobre banda del resumen general
El título, el período, la moneda y los totales del PDF del resumen general SHALL ir sobre una banda de
fondo `#143a40`, con el título y los valores en blanco y los rótulos en `#a9c4c4`. El total de
ingresos SHALL salir en `#4fc98d`, el de gastos en `#ff9b8f` y el neto en `#4fc98d` si es cero o
positivo y en `#ff9b8f` si es negativo. Cada texto sobre la banda SHALL tener un contraste de al menos
4,5:1 con ella, para seguir legible en blanco y negro.

#### Scenario: Encabezado del mes en curso del escenario
- **WHEN** el usuario del escenario pide el resumen del mes en curso
- **THEN** el título, el período, la moneda y los totales están sobre la banda `#143a40`, el título va en blanco, los rótulos en `#a9c4c4`, los ingresos y el neto en `#4fc98d` y los gastos en `#ff9b8f`

#### Scenario: Neto negativo
- **WHEN** el rango solo tiene gastos por 620.000
- **THEN** el neto -620.000 sale en `#ff9b8f`

#### Scenario: Legible en blanco y negro
- **WHEN** el PDF se imprime en escala de grises
- **THEN** cada texto sobre la banda o sobre una cabecera de tabla tiene un contraste de al menos 4,5:1 con su fondo

### Requirement: Textos y tablas del resumen general
En el resumen general, los títulos de sección SHALL salir en `#0d6e6a`, el texto en `#1b2427` y los
rótulos secundarios en `#56636a`. Las cabeceras de las tablas SHALL tener fondo `#f1f4f4` y una línea
inferior `#e2e8e9`; las filas del detalle SHALL alternar blanco y `#f7f9f9`, y el monto de un ingreso
SHALL salir en `#0b7a3e`.

#### Scenario: Rótulos secundarios
- **WHEN** el resumen tiene un monto en la moneda de la cuenta, un bloque sin categorías, o el rango está vacío
- **THEN** ese monto, la línea del bloque sin categorías, el aviso de rango vacío y el pie salen en `#56636a`

#### Scenario: Títulos de sección
- **WHEN** el usuario pide el resumen de un rango con ingresos y gastos
- **THEN** el título de la gráfica, el de ingresos por categoría, el de gastos por categoría y el del detalle salen en `#0d6e6a`

#### Scenario: Cabeceras y filas del detalle
- **WHEN** el detalle tiene tres filas
- **THEN** sus encabezados están sobre un fondo `#f1f4f4` con una línea `#e2e8e9` debajo, la primera y la tercera fila van sobre blanco y la segunda sobre `#f7f9f9`

#### Scenario: Monto de un ingreso y de un gasto en el detalle
- **WHEN** el detalle tiene un ingreso de 5.300.000 COP y un gasto de 41.000 COP
- **THEN** el monto del ingreso sale en `#0b7a3e` y el del gasto en `#1b2427`

#### Scenario: Cabeceras de las tablas de categorías
- **WHEN** el rango tiene ingresos y gastos
- **THEN** los encabezados de las dos tablas de categorías tienen fondo `#f1f4f4`, una línea inferior `#e2e8e9` y un contraste de al menos 4,5:1 con su texto

### Requirement: Colores de la gráfica del resumen general
La gráfica del resumen general SHALL dibujar los ingresos en `#2e9e6a` y los gastos en `#d4683a`, los
gastos además con trazo discontinuo, y la rejilla en `#e2e8e9`, con los rótulos de los ejes y la
leyenda en `#56636a`, los mismos colores de la gráfica de Inicio del front.

#### Scenario: Colores de la gráfica
- **WHEN** el usuario pide el resumen de un rango con movimientos
- **THEN** la serie de ingresos es `#2e9e6a`, la de gastos `#d4683a` y discontinua, la rejilla `#e2e8e9`, y los rótulos de los ejes y la leyenda `#56636a`

### Requirement: Pie de página del resumen general
Cada página del PDF del resumen general SHALL terminar con un pie «Página n de m», donde n es el
número de la página y m el total de páginas del PDF, o «Page n of m» si el idioma del usuario es
inglés. El pie SHALL ocupar el margen inferior, de modo que el espacio para el contenido de cada página
sea el mismo que sin él.

#### Scenario: PDF de varias páginas en español
- **WHEN** un usuario con idioma `es` pide un resumen cuyo PDF tiene 3 páginas
- **THEN** las páginas terminan en «Página 1 de 3», «Página 2 de 3» y «Página 3 de 3»

#### Scenario: Usuario en inglés
- **WHEN** un usuario con idioma `en` pide un resumen de una página
- **THEN** la página termina en «Page 1 of 1»

#### Scenario: Rango vacío
- **WHEN** el usuario pide el resumen de un rango sin movimientos
- **THEN** el PDF tiene una página y termina en «Página 1 de 1»
