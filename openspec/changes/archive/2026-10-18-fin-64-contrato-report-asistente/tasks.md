# Tasks

## 1. Contrato de `report` y `balance` en el asistente

Sin skills de dominio: solo cambia documentación.

La forma real sale de `AssistantMessageResponse`
(`src/main/java/com/oscargabriel/financeapp/ia/infrastructure/adapter/in/web/dto/`): `ReportView` y
`ReportItem` para `report`, `BalanceView` y `AccountView` para `balance`. Las reglas de la lista
salen de `AssistantReport.of` (las transferencias no suman) y de `AsistenteReporteR2dbcAdapter`
(solo confirmados, `occurred_at <= asOf`, orden `occurred_at DESC, id DESC`, `LEFT JOIN` de la
categoría). Ya leídos en la propuesta: no hace falta volver a explorarlos.

- [x] 1.1 En `docs/api/asistente.md`, tabla de intents de la respuesta 200 (filas `LIST_TRANSACTIONS`
  y `GET_BALANCE`, hoy en las líneas 136-137): reemplazar «con la forma de `GET /api/reports/…`» por
  la descripción corta del objeto y un enlace a su sección nueva. Verificación:
  `grep -n "con la forma de" docs/api/asistente.md` no devuelve nada.
- [x] 1.2 En `docs/api/asistente.md`, después del párrafo «Solo viene el objeto del `intent`…» y antes
  de **A tener en cuenta**, una sección para `report` con un ejemplo JSON de una respuesta
  `LIST_TRANSACTIONS` (un gasto en USD, un ingreso y una transferencia) y la tabla de sus campos:
  `from`, `to` (`YYYY-MM-DD`), `currencyCode` (moneda base del usuario), `income`, `expense`, `net`
  (en esa moneda; las transferencias no suman) y `transactions`, cada una con `id`, `type`,
  `amount` y `currencyCode` (los del movimiento, sin convertir), `description`, `occurredAt` (UTC),
  `account` (nombre; la de origen en una transferencia) y `category` (nombre, `null` en una
  transferencia). Decir el orden (del más reciente al más antiguo), que solo van confirmados y sin
  lo programado, que los valores coinciden con `GET /api/reports/transactions` y qué campos de ese
  reporte no vienen (`totalsByType`, `totalsByCategory`, `amountBase`, `scheduled`, ids de cuenta y
  categoría). Verificación: cada nombre de campo del ejemplo y de la tabla coincide con un
  componente de `ReportView` o `ReportItem`, y con los `jsonPath` de
  `AssistantControllerTest` (líneas 185-197).
- [x] 1.3 En la misma zona, una sección para `balance` con un ejemplo JSON de una respuesta
  `GET_BALANCE` (una cuenta débito y una de crédito) y la tabla de sus campos: `from`, `to`,
  `currencyCode`, `income`, `expense`, `net` (los de `period` en `/reports/balance`), `allTimeNet`
  (`allTime.net`) y `accounts`, cada una con solo `name`, `currencyCode` y `currentBalance`. Decir
  qué no viene (`allTime.income`, `allTime.expense`, `debitBalance`, y de cada cuenta `id`, `type`,
  `creditLimit` y `availableCredit`). Verificación: los campos coinciden con `BalanceView` y
  `AccountView`, y con el escenario *Solo los campos livianos del saldo* de la spec `asistente`.
- [x] 1.4 Revisar que `docs/api/contrato-api.md` (fila de `POST /api/assistant/messages`, línea 62) no
  describa la respuesta y por eso no cambie. Verificación: lectura de la fila.

## 2. Verificación

- [x] 2.1 `.\gradlew.bat build` en verde, con el conteo de tests.
- [x] 2.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con el
  conteo de requests y de assertions.

## Workflow follow-up

- Archivar el change en la misma rama (`skip_specs`: no hay delta que fusionar).
- PR a `dev` con la evidencia; FIN-64 a `Por revisar`. FIN-115 queda desbloqueada.
