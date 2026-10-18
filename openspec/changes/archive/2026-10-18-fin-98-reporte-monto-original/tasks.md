# Tasks

## 1. Bruno: lo recibido en el reporte, fallando

Skills: `bruno-cli`.

- [x] 1.1 `bruno/reports/reporte-mes.yml`: sumar `"originalAmount"` y `"originalCurrencyCode"` a la lista de
  `have.all.keys` del test «devuelve el contrato del reporte» (línea 33), después de `"destinationAmount"`,
  y un test que compruebe que todos los movimientos de `prueba@` los traen en `null` (ninguno se
  convirtió en `test-data.sql`). Se verifica con `bru run reports -r --env local` contra la app de `dev`:
  tiene que fallar por las claves que faltan.
- [x] 1.2 `bruno/transactions/multimoneda-aprobar-gasto-convertido.yml` (seq 73): `POST
  {{baseUrl}}/transactions/{{idGastoConvertido}}/approve` con `{{tokenTransacciones}}`; asserts 200,
  `res.body.status` `CONFIRMED`, `originalAmount` 41000 y `originalCurrencyCode` COP. Doc: se aprueba al
  final de la carpeta porque `multimoneda-saldos*.yml` cuentan la cuenta en USD sin él (`design.md`).
- [x] 1.3 `bruno/transactions/multimoneda-reporte-lo-recibido.yml` (seq 74): script previo que fija
  `primerDiaMultimoneda` y `ultimoDiaMultimoneda` del mes en curso, como
  `bruno/reports/categorias-escenario.yml`; `GET {{baseUrl}}/reports/transactions?from=…&to=…&accountId={{idUsd}}` (el
  parámetro es `accountId`, repetible)
  con `{{tokenTransacciones}}`. Tests: el movimiento `idGastoConvertido` trae `amount` 10, `currencyCode`
  USD, `originalAmount` 41000 y `originalCurrencyCode` COP; `idGastoUsd` y todos los demás traen los dos en
  `null`; el total de `EXPENSE` en `totalsByType` es la suma de `amountBase` de los `EXPENSE` con
  `scheduled` en `false`. Corrido contra la app de `dev`, falla por los campos.
- [x] 1.4 `bruno-personal/`: nada que replicar, y se comprueba que siga así. La ruta, el cuerpo y la
  autenticación del reporte no cambian; `bruno-personal/reportes/movimientos.yml` no lista los campos de
  la respuesta (no nombra `destinationAmount`, comprobado al proponer); y 1.2 y 1.3 son del escenario de
  prueba. Se verifica con `grep -n "destinationAmount" bruno-personal/reportes/movimientos.yml` vacío.

## 2. Los dos campos en el reporte

Skills: ninguna (se agregan componentes a un record y a un DTO que ya existen, sin cambiar su forma).

- [x] 2.1 `ReportMother` (`src/test/java/.../core/support/`): agregar los dos argumentos nuevos, en `null`,
  en `unGasto`, `cuota`, `deLaSerie` (copian los de `t`), `unIngreso` y `unaTransferenciaEnDolares`, y un
  `unGastoConvertido(String instante)`: 10 USD sobre `CUENTA_ID` en `MERCADO_ID` ("Mercado"), `amountBase`
  41000, `originalAmount` 41000 y `originalCurrencyCode` COP.
- [x] 2.2 Test del caso de uso, fallando: en `TransactionReportUseCaseTest`, junto a
  `conservaElMontoDeDestinoQueTraeElPuerto`, `conservaLoRecibidoQueTraeElPuerto` (el convertido conserva
  41000 COP, el gasto común trae `null`) y `loRecibidoNoSumaEnLosTotales` (convertido más `unGasto` de
  85000: el total de `EXPENSE` es 126000 y `count` 2, igual en la categoría).
- [x] 2.3 Test de la capa web, fallando: en `TransactionReportControllerTest.devuelveElReporteConElFormatoDelContrato`,
  `originalAmount` y `originalCurrencyCode` con `hasJsonPath()` e `isEqualTo(null)` en la transferencia
  y en el gasto, y un test nuevo `devuelveLoRecibidoDeUnGastoConvertido` con `unGastoConvertido`:
  `originalAmount` 41000.0 y `originalCurrencyCode` "COP".
- [x] 2.4 `ReportedTransaction`: componentes `BigDecimal originalAmount` y `String originalCurrencyCode`
  después de `destinationAmount`, y la línea del javadoc. `TransactionReportR2dbcAdapter`:
  `t.original_amount, t.original_currency_code` en `SQL_CONFIRMADOS` después de `t.destination_amount`, y
  los dos `row.get` en `toDomain`. `TransactionReportResponse.Item`: los dos componentes después de
  `destinationAmount`, en `Item.from` y en el javadoc. Se verifica con los tests de 2.2 y 2.3 en verde y
  con `bru run reports -r --env local` y `bru run transactions -r --env local` en verde contra la app de
  la rama.
- [x] 2.5 `docs/api/reportes.md`: los dos campos en el ejemplo del 200 (líneas 115-151) y una fila en la
  tabla de campos, después de `destinationAmount`: lo recibido de un movimiento convertido, `null` en todo
  lo demás, sin sumar en ningún total. `docs/api/transacciones.md` (línea 134-135): el reporte trae los
  tres campos. `docs/api/contrato-api.md` no cambia: la fila del endpoint no nombra campos. Se verifica
  leyendo el ejemplo contra la respuesta de 1.3.

## 3. Verificación

- [x] 3.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura de línea y de rama.
- [x] 3.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con el
  conteo de requests y de tests, sin omitidos y con `check-saldos.sql` sin cuentas descuadradas.
