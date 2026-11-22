# Proposal

Origen: FIN-35, del epic FIN-1 (Movimientos: alta, consulta, series y cuotas). Migrada de Notion
como FA-145; surgió al archivar FA-133 el 11-10-2026.

## Why

El contrato de `POST /api/transactions` que se decidió en FA-26 (todo o nada, tope de 500, 400 con
todos los errores indexados, sin idempotencia) vive solo en la memoria `contrato-alta-lote` de
Claude y, en parte, en `docs/api/transacciones.md`. La spec `transacciones` no lo dice, y la regla
del repo pide que lo que describe una memoria pase a la spec y la memoria se borre. Hacerlo en
FA-133 sin pasarlo habría perdido el porqué.

## What Changes

- La spec `transacciones` gana cuatro requisitos que describen lo que el alta en lote ya hace: todo
  o nada, entre 1 y 500 elementos, todos los errores de una pasada con su índice, y sin
  idempotencia. No cambia ningún comportamiento ni el contrato.
- El porqué de cada decisión y cuándo revisarla quedan en `design.md`.
- Un request nuevo de Bruno comprueba el único punto que la colección no cubría: reenviar el mismo
  lote crea los movimientos otra vez.
- Se borra la memoria `contrato-alta-lote` y su línea de `MEMORY.md`.

Decisiones del epic FIN-1 que aplica: «Las cuentas que no son de crédito no pueden quedar con saldo
negativo; la regla la impone el back» (11-10-2026), que ya está en la spec como «Saldo suficiente
en el alta en lote» y no se toca; el requisito de todo o nada la nombra como uno de los rechazos que
no guardan nada.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `transacciones`: cuatro requisitos nuevos (ADDED) sobre el alta en lote, sin cambio de
  comportamiento.

## Fuera de alcance

- Pasar a aceptación parcial del lote cuando el origen sea un bot o un correo que no puede
  reintentar. Descartado al proponer: hoy no hay pedido; el punto de revisión queda escrito en
  `design.md`.
- Idempotencia o deduplicación del alta. Descartado al proponer: queda para la deduplicación de la
  ingesta (etapa 16), y `design.md` lo registra.
- Cambiar `docs/api/transacciones.md`. Descartado al proponer: ya describe los cuatro puntos.

## Impact

- `openspec/specs/transacciones/spec.md` al archivar.
- `bruno/transactions/`: dos requests nuevos al final de la carpeta. No se replican en
  `bruno-personal/`: no cambian el endpoint, y contra Neon crearían movimientos duplicados reales.
- Memoria persistente de Claude: se borra `contrato-alta-lote.md` y su línea del índice.
- Sin cambios de código de producción, de API ni de base.
