# Proposal

Origen: FIN-288, del epic FIN-1 (movimientos). Es el punto 2 de rendimiento de la revisión de
seguridad y rendimiento del back; el encargo del usuario, del 10-11-2026, fue:

> ejecuta todos excepto el punto 1 de rendimiento y 3 y 4 de seguridad

## Why

`TransactionR2dbcAdapter.saveAll` inserta con `concatMap(insertar)`: una sentencia, y un viaje a la
base, por movimiento, más una por cada parte compartida y otra por cada pendiente que recibe otra
persona. Un lote de 500 son 500 viajes, y con Cloud Run y Neon en continentes distintos (FIN-24) cada
uno cuesta del orden de 80 a 100 ms: el alta de un lote grande tarda decenas de segundos.

## What Changes

- Los movimientos de un lote se insertan con **una sola sentencia** `INSERT … SELECT … FROM unnest(…)`
  sobre un arreglo por columna, con el mismo número de parámetros para 1 fila que para 500. Igual las
  partes compartidas (`finance.expense_shares`) y los pendientes de otras personas. Cada sentencia
  corre solo si tiene filas: un lote son 1 a 3 sentencias de inserción, nunca una por fila.
- Las dos variantes de `saveAll`, la inserción del ingreso de quien pagó en `payShare` y las cuotas
  que agrega `confirmAll` al convertir un pendiente con cuotas (`convertir` → `saveAll`) pasan por esa
  misma inserción. `INSERTAR` e `insertar(Transaction)` desaparecen: queda un solo SQL de alta de
  movimientos.
- Los triggers `trg_transactions_usd_equivalent` y `trg_transactions_sync_balance` siguen corriendo
  fila a fila dentro de la base; el 502 de `SinTasaDeCambio` sale igual, porque el `FX001` del trigger
  aborta la sentencia entera.
- El armado de los arreglos va en dos clases auxiliares del paquete de persistencia, probadas con
  JUnit; el adapter, fuera de la suite y de la cobertura por decisión del proyecto, solo las usa.

Lo que no cambia, y que cada criterio de la tarea exige:

- El contrato de `POST /api/transactions` (cuerpo, respuesta, códigos) y el puerto
  `TransactionRepositoryPort`.
- El orden de la respuesta: el adapter devuelve la lista que recibió, en su orden, y los ids (UUID v7)
  los genera la app antes de insertar, así que los de un grupo de pendientes conservan su orden.
- Todo o nada: las sentencias van dentro de la misma transacción que hoy.
- Los saldos: los triggers no cambian.

Es una `Tarea` `deuda-tecnica` sin comportamiento observable: lleva `skip_specs: true` y `design.md`.
La verificación del número de sentencias es manual (el log de consultas del driver con un lote de 1 y
uno de 500): la suite no habla con la base y Bruno no ve las sentencias.

Decisiones del epic FIN-1: ninguna toca la inserción. La regla de saldo no negativo (FA-133,
11-10-2026) se valida en el caso de uso antes de insertar y no cambia.

## Fuera de alcance

- El punto 1 de rendimiento, que el usuario dejó fuera del encargo.
- Las demás escrituras fila a fila: `confirmAll` con varias compras en cuotas (`concatMap` por compra
  en `TransactionR2dbcAdapter.confirmAll` y en `PendingApprovalUseCase`), el `concatMap` de
  `CambiosDelGrupoAdapter` y la inserción de compras (`FilaDeCompra`). Quedaron fuera con el aprobado
  del 13-11-2026, que no las sumó a FIN-288: se registran como issue nuevo en `pendiente` en el paso
  de descubrimientos de la implementación.
- Las lecturas previas del caso de uso (planes, categorías, conversión de moneda por movimiento).
- Cambiar los triggers o el esquema.
