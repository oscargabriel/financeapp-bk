# Proposal

Origen: FIN-98, epic FIN-74 (Calidad y mantenimiento). Surgió al aplicar FIN-96, que dejó en la demo un
gasto que llegó en USD a la Mastercard en COP y ya está aprobado.

## Why

`GET /api/reports/transactions` no trae `originalAmount` ni `originalCurrencyCode`: solo los traen el
alta, el PATCH, los pendientes y la aprobación. Una vez que se aprueba un movimiento convertido, el front
no tiene dónde leer lo que se recibió, y FIN-99 (la lista de movimientos del front) lo necesita.

## What Changes

- Cada movimiento de `GET /api/reports/transactions` trae `originalAmount` y `originalCurrencyCode`:
  lo que se recibió si el movimiento llegó en otra moneda que la de su cuenta y se convirtió, y `null`
  en todo lo demás. Se agregan al final de los campos del movimiento; ningún campo existente cambia.
- Ninguno de los dos suma en `totalsByType`, `totalsByCategory` ni `net`, que siguen sumando
  `amountBase`.
- `docs/api/reportes.md` documenta los dos campos, y `docs/api/transacciones.md` deja de decir que el
  reporte no los trae.

Decisiones del epic que aplica: el contrato va en un archivo por recurso, con `contrato-api.md` como
índice (14-10-2026). La de un port y un use case por controller (16-10-2026) ya la cumple el reporte
desde FIN-132: el campo viaja por `TransactionReportPort` y `TransactionReportUseCase` sin
operaciones nuevas.

## Capabilities

### New Capabilities

### Modified Capabilities
- `reportes`: el requisito *Cada movimiento del reporte* suma `originalAmount` y
  `originalCurrencyCode`, y *Totales del reporte* aclara que no suman.

## Fuera de alcance

- El resumen de Inicio (`GET /api/home/summary`): sus últimos gastos y sus gastos más costosos salen de
  la misma consulta, pero su respuesta tiene su propia forma y no cambia.
- Las lecturas del asistente (`Asistente*R2dbcAdapter`), que tienen consultas propias.
- Mostrar lo recibido en la lista del front: es FIN-99, componente `Frontend`.
- La demo y `test-data.sql`: el escenario de Bruno crea y aprueba su propio gasto convertido.

## Impact

- `core`: `ReportedTransaction`, `TransactionReportR2dbcAdapter` (la consulta compartida
  `SQL_CONFIRMADOS`), `TransactionReportResponse.Item`.
- Tests: `ReportMother`, `TransactionReportUseCaseTest`, `TransactionReportControllerTest`.
- Bruno: `bruno/reports/reporte-mes.yml` (contrato de claves) y dos requests nuevos en
  `bruno/transactions/`.
- Contrato: `docs/api/reportes.md` y `docs/api/transacciones.md`. Es un campo agregado a la respuesta:
  no rompe a los clientes actuales.
