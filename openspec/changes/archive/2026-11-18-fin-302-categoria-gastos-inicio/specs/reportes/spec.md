## MODIFIED Requirements

### Requirement: Últimos gastos del resumen de Inicio
`latestExpenses` SHALL traer los 5 gastos (`EXPENSE`) confirmados y ya ocurridos más recientes del
usuario, de cualquier fecha, del más reciente al más antiguo. Cada uno SHALL traer `id`,
`description`, `categoryId` (UUID de la categoría), `categoryName`, `occurredAt`, `amount` y
`currencyCode` en la moneda de su cuenta, y `amountBase` en la moneda base. Los dos campos de
categoría SHALL ser `null` si el gasto carece de categoría. Con menos de 5, SHALL traer los que haya.

#### Scenario: Escenario con más de cinco gastos
- **WHEN** el usuario del escenario pide el resumen
- **THEN** `latestExpenses` trae 5 gastos ordenados por `occurredAt` descendente, ninguno posterior al momento actual

#### Scenario: Pendientes y programados fuera
- **WHEN** `saldo@financeapp.local`, con un gasto confirmado de 200000 de hace una hora, uno de 10 USD de hace 40 días, uno pendiente de 50000 y uno programado de 70000 para el mes siguiente, pide el resumen
- **THEN** `latestExpenses` trae solo los dos confirmados: el de 200000 y el de 10 USD con `amountBase` 39000

#### Scenario: Gasto reciente con categoría
- **WHEN** `GET /api/reports/home` incluye un gasto con categoría en `latestExpenses`
- **THEN** la respuesta es 200 y el gasto trae el UUID de esa categoría en `categoryId`, junto con su `categoryName`

#### Scenario: Gasto reciente sin categoría
- **WHEN** `GET /api/reports/home` incluye un gasto sin categoría en `latestExpenses`
- **THEN** la respuesta es 200 y el gasto trae `categoryId` y `categoryName` presentes con valor JSON `null`

### Requirement: Gastos más costosos del mes en el resumen de Inicio
`topExpenses` SHALL traer hasta 5 gastos confirmados y ya ocurridos del mes en curso, de mayor a
menor `amountBase`, con los campos de `latestExpenses` (incluidos `categoryId` y `categoryName`) y
`shareOfTop`: su `amountBase` sobre el del primero × 100, a 2 decimales (mitad hacia arriba). El
primero SHALL traer 100. Un empate SHALL ordenarse por `occurredAt` descendente.

#### Scenario: Más costosos del escenario
- **WHEN** el usuario del escenario pide el resumen
- **THEN** `topExpenses` trae 5 gastos del mes en curso ordenados por `amountBase` descendente, el primero con `shareOfTop` 100 y los demás con su proporción

#### Scenario: Se ordena por la moneda base
- **WHEN** la persona, con moneda COP, tiene en el mes un gasto de 50 USD (`amountBase` 205000) y uno de 150000 COP
- **THEN** el de 50 USD va primero y el de 150000 trae `shareOfTop` 73.17

#### Scenario: Mes sin gastos
- **WHEN** el usuario no tiene gastos ya ocurridos en el mes en curso
- **THEN** `topExpenses` es una lista vacía

#### Scenario: Gasto más costoso con categoría
- **WHEN** `GET /api/reports/home` incluye un gasto con categoría en `topExpenses`
- **THEN** la respuesta es 200 y el gasto trae el UUID de esa categoría en `categoryId`, junto con su `categoryName`

#### Scenario: Gasto más costoso sin categoría
- **WHEN** `GET /api/reports/home` incluye un gasto sin categoría en `topExpenses`
- **THEN** la respuesta es 200 y el gasto trae `categoryId` y `categoryName` presentes con valor JSON `null`
