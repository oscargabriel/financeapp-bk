# Tasks

## 1. Rango absoluto y límite de filtros en `/api/reports/transactions` y `/api/reports/balance`

Skills: `java-exceptions`, `bruno-cli`.

- [x] 1.1 Crear los requests Bruno de rechazo de rango y filtros (fallando antes del código): `bruno/reports/reporte-fecha-anterior-al-minimo.yml`, `bruno/reports/reporte-fecha-posterior-al-maximo.yml`, `bruno/reports/reporte-filtro-mas-de-50.yml`, `bruno/reports/saldo-fecha-anterior-al-minimo.yml` y `bruno/reports/saldo-fecha-posterior-al-maximo.yml` (verifican 400 `VALIDATION_ERROR` con el `field` esperado).
- [x] 1.2 Agregar `error.validacion.filtro-max-elementos` en `src/main/resources/messages.properties` y `src/main/resources/messages_en.properties` (inglés natural); verificar que las claves resuelven en los tests de controlador.
- [x] 1.3 Acotar `from >= 2000-01-01` en `TransactionReportFilter` (constructor compacto, `FECHA_MINIMA`) y `to <= hoy + 1 año` en `TransactionReportUseCase` (`transactions` y `balance`, inyectando `UserRepositoryPort` y usando `ZonaDelUsuario.de(usuarios, userId)` antes de `alDia.ponerAlDia` y de las consultas). Riesgo: contrato de reportes. Verificar con `TransactionReportUseCaseTest` (rechazo por `from < 2000-01-01`, `to > hoy + 1 año`, borde de cambio de día por zona horaria, extremos permitidos y sin llamar a `alDia` ni queries al fallar).
- [x] 1.4 Limitar `categoryId`, `accountId` y `type` a un máximo de 50 valores antes de deduplicar en `TransactionReportController.parseAll` (`MAX_ELEMENTOS_FILTRO = 50`, `400` `VALIDATION_ERROR` en el campo del parámetro). Riesgo: contrato de reportes. Verificar con `TransactionReportControllerTest` (51 valores en `categoryId`, `accountId` y `type` —repetidos y separados por coma— rechazados en su campo sin llamar al puerto, y 50 valores válidos aceptados).
- [x] 1.5 Actualizar `docs/api/reportes.md` (secciones `GET /api/reports/transactions` y `GET /api/reports/balance`) y `docs/api/contrato-api.md` (filas correspondientes), y replicar los cinco requests nuevos de `bruno/reports/` en `bruno-personal/reports/` sin ejecutarlos.

## 2. Rango absoluto en `GET /api/monthly-spending`

Skills: `java-exceptions`, `bruno-cli`.

- [x] 2.1 Crear los requests Bruno de rechazo de rango mensual (fallando antes del código): `bruno/monthly-spending/gasto-mensual-mes-anterior-al-minimo.yml` y `bruno/monthly-spending/gasto-mensual-mes-posterior-al-maximo.yml` (verifican 400 `VALIDATION_ERROR` en `from` y `to`).
- [x] 2.2 Agregar `error.rango.mes-inicial-minimo` y `error.rango.mes-final-maximo` en `src/main/resources/messages.properties` y `src/main/resources/messages_en.properties` (inglés natural).
- [x] 2.3 Acotar `from >= 2000-01` en `MonthRange` (`MES_MINIMO` en constructor compacto, y en `resolve` acotar `inicio` a `MES_MINIMO` cuando `from == null`) y `to <= mes de hoy + 1 año` en `GetMonthlySpendingUseCase` (inyectar `UserRepositoryPort`, resolver `currentMonth` con `ZonaDelUsuario.de(usuarios, userId)`, validar `to > currentMonth.plusYears(1)` sobre `field = "to"` antes de `alDia.ponerAlDia`). Riesgo: contrato de reportes. Verificar con `MonthRangeTest` y `GetMonthlySpendingUseCaseTest` (`from < 2000-01`, `to > mes de hoy + 1 año`, borde de cambio de mes por zona horaria, solo `to=2000-05` acotado a `2000-01`, extremos permitidos y sin invocar `alDia` ni `query` al fallar).
- [x] 2.4 Actualizar `docs/api/reportes.md` (sección `GET /api/monthly-spending`) y `docs/api/contrato-api.md` (fila correspondiente), y replicar los dos requests nuevos de `bruno/monthly-spending/` en `bruno-personal/monthly-spending/` sin ejecutarlos.

## 3. Límite de `shares` y normalización de `affiliationId` en `POST /api/transactions`

Skills: `bruno-cli`.

- [x] 3.1 Crear los requests Bruno de validación de partes (fallando antes del código): `bruno/shares/persona-repetida-mayusculas.yml` y `bruno/shares/mas-de-50-partes.yml` (verifican 400 `VALIDATION_ERROR` en `[0].shares`).
- [x] 3.2 Agregar `error.validacion.partes-max-50` en `src/main/resources/messages.properties` y `src/main/resources/messages_en.properties` (inglés natural).
- [x] 3.3 Anotar `CreateTransactionRequest.shares` con `@Size(max = 50, message = "error.validacion.partes-max-50")` y actualizar `ReglasDePartes.Validador.error` para normalizar `affiliationId` con `trim().toLowerCase(Locale.ROOT)` y validar unicidad sobre el `UUID` resuelto (`UUID.fromString(normalizado).toString()`, cayendo a `normalizado` si no es UUID). Riesgo: contrato de alta de movimientos. Verificar con `CreateTransactionRequestTest` (51 partes rechazadas en `shares`, 50 partes válidas aceptadas y mismo UUID con distinta capitalización rechazado en `shares`).
- [x] 3.4 Actualizar `docs/api/transacciones.md` (sección `POST /api/transactions`) y `docs/api/contrato-api.md` (fila correspondiente), y replicar los dos requests nuevos de `bruno/shares/` en `bruno-personal/shares/` sin ejecutarlos.

## 4. Verificación

- [x] 4.1 Ejecutar la verificación completa (`gradlew build` y `verificar-bruno.ps1 -RecargarDatos` mediante la skill `verificar`) y reportar los conteos reales de tests JUnit, cobertura y requests/aserciones Bruno en verde.
