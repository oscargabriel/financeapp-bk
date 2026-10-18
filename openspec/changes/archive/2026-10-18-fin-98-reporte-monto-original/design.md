# Design

## Context

Las columnas `original_amount` y `original_currency_code` de `finance.transactions` existen desde FA-51
y no cambian al ajustar `amount` antes de aprobar. El reporte las deja fuera de `SQL_CONFIRMADOS`, la
consulta que comparten `findByUser`, `findLatestExpenses` y `findTopExpenses` de
`TransactionReportR2dbcAdapter`. El resumen de Inicio también lee `ReportedTransaction`, pero arma su
propia respuesta.

`test-data.sql` no tiene ningún movimiento convertido para `prueba@`, y la colección cuenta sus
movimientos (`reporte-mes.yml` espera 15) y sus totales. En `bruno/transactions/`, el gasto convertido
`idGastoConvertido` (41000 COP sobre la cuenta en USD, 10 USD) queda pendiente desde el seq 42 hasta el
final de la carpeta: nada lo aprueba ni lo rechaza, y el usuario de esa carpeta no se usa en otras.

## Goals / Non-Goals

**Goals:** que los dos campos viajen de la base a la respuesta sin tocar los totales.

**Non-Goals:** cambiar la forma del resumen de Inicio, que lee el mismo record.

## Decisions

**Los dos campos van en `ReportedTransaction`, no en un record aparte del reporte.** El resumen de
Inicio lee el mismo record pero no los expone, así que no le cambia nada. Separar un record solo
para el reporte duplicaría el mapeo de la fila sin ganar nada.

**El escenario de Bruno aprueba el gasto convertido que ya crea `bruno/transactions/`, al final de esa
carpeta.** Dos requests nuevos después del seq 72: uno aprueba `idGastoConvertido` y otro pide el
reporte del mes filtrado por la cuenta en USD. Ahí están el convertido y los que no se convirtieron:
`Suscripcion en dolares`, que llegó en la moneda de la cuenta, y las transferencias en USD.
- Descartado: agregar un gasto convertido a `prueba@` en `test-data.sql`. Movería el conteo y los
  totales que verifican `reporte-mes.yml` y otros requests de `bruno/reports/`, y la demo de
  `demo@` ya tiene su propio convertido (FIN-96).
- Descartado: aprobarlo antes, junto a `multimoneda-pendientes.yml`. `multimoneda-saldos.yml` y
  `multimoneda-saldos-final.yml` cuentan el saldo de la cuenta en USD sin él. Al final de la carpeta
  ya no lo cuenta nadie, y `check-saldos.sql` lo cubre después de la corrida.

## Risks / Trade-offs

- [El request del reporte depende del orden de la carpeta] → Usa las variables que la carpeta ya fija
  (`idUsd`, `idGastoConvertido`, `tokenTransacciones`) y calcula el rango del mes en su propio script
  previo, como `bruno/reports/categorias-escenario.yml`, sin depender de otra carpeta.
