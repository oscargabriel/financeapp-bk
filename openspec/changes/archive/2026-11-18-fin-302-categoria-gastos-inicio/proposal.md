# Proposal

## Why

FIN-302, del epic FIN-2, salió de la revisión del 10-11-2026. Los gastos de Inicio solo incluyen el nombre de la categoría y el cliente necesita su identificador para encontrar el color elegido por el usuario en `GET /api/categories`.

FIN-2 acordó que Inicio recibe del API los datos que presenta (16-10-2026) y que el color elegido para cada categoría se muestra como un punto junto al nombre (24-10-2026 y 10-11-2026).

## What Changes

- Agregar `categoryId` en cada elemento de `latestExpenses` y `topExpenses` de `GET /api/reports/home`. El campo contiene el UUID de la categoría o `null` si el gasto carece de categoría.
- Documentar el campo en la tabla y el ejemplo de la respuesta, así como en el índice del contrato.
- Cubrir el valor del campo y su presencia en JSON con WebTestClient, y verificar la respuesta contra el escenario real con Bruno.

## Capabilities

### New Capabilities

### Modified Capabilities

- `reportes` incorpora el identificador de categoría al contrato de las dos listas de gastos de Inicio.

## Impact

El DTO de Inicio obtiene el UUID de `ReportedTransaction`, que ya lo carga para las dos listas. La respuesta conserva los campos, los filtros y el orden actuales. El consumidor puede buscar la categoría por UUID.

## Fuera de alcance

- Mostrar el punto de color junto a la categoría en Inicio. FIN-305.
- Incluir el color dentro de la respuesta de Inicio. Descartado al proponer: `GET /api/categories` ya devuelve el color y el cliente guarda ese catálogo.
