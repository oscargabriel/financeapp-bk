# Design

## Context

Ver proposal.md (Why). El alta en lote ya cumple los cuatro puntos: el controlador valida tamaño y
formato con la validación de método (`@Size(max = TOPE_LOTE)` y `@Valid` por elemento) antes de
llamar al caso de uso; `CreateTransactionsUseCase` valida las referencias del lote entero y el
saldo antes de escribir, y responde con un `Mono` de la lista para no mandar el 201 antes de que
falle un INSERT. Las decisiones se tomaron en FA-26 (21 y 24-09-2026) y las implementó FA-27; este
change solo escribe su porqué donde dura.

## Goals / Non-Goals

**Goals:** que la spec diga el contrato del alta en lote y que el porqué de cada decisión deje de
depender de una memoria de Claude.

**Non-Goals:** cambiar el comportamiento del alta.

## Decisions

### 1. Todo o nada, en una sola transacción (21-09-2026)

Si un elemento falla no entra ninguno. El origen hoy es una persona que carga JSON a mano: corregir y
reintentar el lote entero es más barato que reconciliar qué entró. Lo refuerza
`trg_transactions_sync_balance`, que recalcula `current_balance` fila a fila: dentro de una
transacción el saldo es consistente por construcción.

- Descartado: aceptación parcial con un reporte por elemento. Obliga al cliente a reconciliar y
  cambia la forma de la respuesta.
- **Cuándo revisarlo:** cuando el origen sea un bot o un correo que no puede reintentar (etapas 14 y
  16 del roadmap). Pasar a aceptación parcial es un cambio incompatible del contrato.

### 2. Tope de 500 elementos (24-09-2026)

Cubre varios meses de extracto por lote: unos 150 KB con elementos típicos, holgado bajo
`spring.codec.max-in-memory-size` (1 MB). El tope tiene que quedar por debajo del MB con margen: si
el cuerpo lo supera, el codec corta antes que la validación y el cliente recibe el 413 en vez del
«máximo 500». Por eso `notes` tiene tope de 1000 caracteres. Una carga histórica se parte por mes.

- Descartado 1000: con notas largas pasaría del MB antes de llegar al tope.
- Descartado 200: obliga a partir cargas de pocos meses.

### 3. El 400 lista todos los errores, no el primero (24-09-2026)

Se valida el lote entero antes de tocar la base y cada error lleva `field` con el índice
(`[3].amount`). Quien carga el JSON corrige todo en una pasada. Es la misma convención de acumular
que usa el registro de usuarios (FA-12). Los errores de formato salen juntos en la validación del
controlador; con el formato en orden, los de referencias (cuenta, categoría, moneda, partes) salen
juntos en el caso de uso; el tamaño inválido tapa los errores por elemento.

- Descartado: cortar en el primer error. Obliga a tantos reintentos como errores tenga el lote.

### 4. Sin idempotencia en el MVP (21-09-2026)

Un reintento por timeout puede duplicar el lote. El duplicado se borra con
`DELETE /api/transactions/{id}` y el trigger corrige el saldo solo.

- Descartado: una clave de idempotencia por petición. Pide guardar claves y su respuesta para un
  caso que hoy resuelve el usuario a mano.
- **Cuándo revisarlo:** con la deduplicación de la ingesta (etapa 16).

### 5. Verificación del punto 4

La colección cubría los puntos 1 a 3 (`lote-con-elementos-invalidos`, `lote-con-cuenta-ajena`,
`saldos-sin-cambios`, `lote-vacio`, `lote-de-501`, `cuerpo-demasiado-grande`) y
`TransactionControllerTest` el elemento nulo. Para la no idempotencia se agregan dos requests al
final de `bruno/transactions/` que mandan el mismo lote de un ingreso: un ingreso no topa con el
saldo no negativo, y al ir al final no mueve los saldos que comprueban los requests anteriores.

- Descartado: un test unitario del caso de uso. Con mocks no prueba nada que la base no pueda
  contradecir; el duplicado lo decide la base.

## Risks / Trade-offs

- [Que la spec y `docs/api/transacciones.md` digan cosas distintas] → los requisitos se escribieron
  a partir del contrato vigente y de los tests y requests que ya lo comprueban.
