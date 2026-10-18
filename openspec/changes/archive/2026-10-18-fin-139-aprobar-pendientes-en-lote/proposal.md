# Proposal

FIN-139, del epic FIN-9 (Finanzas compartidas).

## Why

Hoy un pendiente se aprueba de a uno, o por grupo con una ruta que es todo o nada y que se niega si el
grupo tiene un compartido. La pantalla de Pendientes del front (FIN-140) necesita aprobar de una vez
los que el usuario seleccione, de cualquier grupo, y saber cuáles se aprobaron y por qué no los demás,
para marcar el error en su fila. FIN-68 ya dejó el rechazo en lote; falta su par.

Decisiones del epic que aplica:

- Los pendientes también se aprueban en lote, con la misma selección que el rechazo y sin pedir
  confirmación (18-10-2026). El cuerpo es el del rechazo en lote: `{"ids": [...]}`, de 1 a 100, sin
  repetidos.
- Aprobar en lote no es todo o nada, a diferencia del rechazo: se aprueban los que se pueden y los
  demás siguen pendientes con su error. No se aprueban los que no tienen cuenta y categoría (un
  compartido) ni los que fallarían al aprobarlos de a uno: cuenta desactivada, categoría borrada,
  saldo insuficiente (18-10-2026).

## What Changes

- Nuevo `POST /api/transactions/pending/approve` con `{"ids": [...]}`. Responde **200** con
  `{"approved": [...], "failed": [...]}`: los aprobados, completos y `CONFIRMED`, y por cada id que
  no se aprobó, su `id` y sus `errors` con el mismo `{code, description, field}` de siempre. Los dos
  en el orden de la petición.
- Cada aprobado tiene el mismo efecto que `POST /api/transactions/{id}/approve` sin cuerpo. Los
  errores de cada id son los de aprobarlo de a uno, con el mismo `field`; el de un compartido es el de
  la confirmación de grupo (`INVALID_STATE` en `accountId`).
- El contrato que el issue dejaba abierto, decidido con el usuario el 18-10-2026:
  - Un id que no existe, ya se rechazó o es de otro usuario sale en `failed` con `NOT_FOUND` en `id`,
    igual para los tres; uno ya confirmado, con `INVALID_STATE` en `status`. **No invalidan la
    petición**: los demás se aprueban.
  - El saldo se acumula **en el orden de la petición**: cada pendiente se aprueba si, sumado a los
    aprobados antes que él en el lote, no deja en negativo una cuenta que no es de crédito. Un ingreso
    que va después no rescata un gasto anterior.
  - Si otra petición aprueba o rechaza alguno en medio, ese sale en `failed` con `NOT_FOUND` en `id`
    (lo que da hoy la carrera al aprobar uno solo) y **los demás se aprueban igual**. Ninguno queda
    aprobado dos veces.
  - Los errores del cuerpo (400) y la autenticación (401) son los del rechazo en lote, y no aprueban
    nada. Un lote en el que ninguno se aprueba también es 200, con `approved` vacío.
- El DTO del cuerpo del rechazo en lote se renombra para servir a los dos.
- `docs/api/transacciones.md`, la fila del índice en `contrato-api.md`, «Lo que el API todavía no
  tiene» y las tablas de errores de `generalidades.md`, y una carpeta nueva de `bruno/`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `transacciones`: se agregan los requisitos de la aprobación de pendientes en lote.

## Impact

- `core`: `TransactionPort` y `TransactionUseCase` (operación `approveBatch`),
  `AprobacionDePendientes` y `SaldoNoNegativo` (validación en orden), `TransactionRepositoryPort` y
  `TransactionR2dbcAdapter` (confirmar los que sigan pendientes y saber cuáles), `TransactionController`
  y sus DTOs.
- Ni esquema ni datos: la carpeta de Bruno registra sus propios usuarios en cada corrida.
- El front (FIN-140) consume el contrato nuevo; no cambia ninguno existente.

## Fuera de alcance

- Elegir cuenta y categoría para varios pendientes compartidos a la vez: se aprueban de a uno con su
  diálogo (fuera de alcance del epic, 18-10-2026).
- Cambiar la confirmación de grupo o el rechazo en lote, que siguen siendo todo o nada.
- Rescatar un gasto del lote con un ingreso que va después, o reordenar el lote para aprobar más: el
  orden lo decide el front.
