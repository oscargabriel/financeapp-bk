## Context

Hoy la compra en cuotas solo nace en `InstallmentPurchaseUseCase.create`, que valida la tarjeta, arma
el plan con el record privado `PlanDeCompra` y guarda con `InstallmentPurchaseRepositoryPort.save`
(INSERT de la compra más `TransactionRepositoryPort.saveAll` de las cuotas, en una transacción del
adapter). Aprobar un pendiente es un `UPDATE ... SET status = 'CONFIRMED'`: `confirm` uno a uno,
`confirmAll` el grupo (transaccional, todo o nada) y `confirmPendingIn` el lote (una sentencia,
devuelve los ids que confirmó). Las reglas de estado previas a confirmar están en
`AprobacionDePendientes`, y las del parche en `TransactionUseCase.ParcheDeMovimiento`. El modelo y el
contrato vienen decididos en FIN-266; este documento decide cómo encajan en el código.

## Goals / Non-Goals

**Goals:**

- Guardar `planned_installment_count` en el pendiente y validarlo en el `PATCH` sobre el movimiento
  resultante.
- Convertir el pendiente en la cuota 1 de una compra nueva, con el mismo `id`, en la misma transacción
  que la crea, en los tres caminos de aprobación.
- Reutilizar el cálculo del alta (`InstallmentPlan`, `PlanDeCompra`) sin copiar reglas.

**Non-Goals:**

- Que el asistente pida o guarde cuotas (FIN-267), ni la pantalla (FIN-268).
- Cambiar `reports/transactions`: solo lista confirmados, donde el campo siempre sería `null`.

## Decisions

### El número de cuotas es un componente más de `Transaction`

`Transaction` gana `Integer plannedInstallmentCount` al final del record. Se lee en `COLUMNAS` y
`toDomain`, se escribe en `INSERTAR` y `ACTUALIZAR`, y `TransactionResponse` lo expone. Así el alta del
asistente (FIN-267) solo tendrá que llenarlo. Descartado: guardarlo fuera del record y leerlo aparte,
que obligaría a cada respuesta a una segunda consulta. El costo es tocar cada `new Transaction(`
(once en `main`, más los tests y `TransactionMother`), que `tasks.md` enumera.

### `plannedInstallmentCount: 1` guarda `NULL` y no evalúa reglas

El contrato dice que 1 deja el pendiente en una cuota y que es la salida para cambiar la cuenta o el
tipo de un pendiente con cuotas. Por eso 1 se acepta sobre cualquier movimiento que el `PATCH` pueda
modificar, y las reglas (gasto `PENDING`, tarjeta con días, fecha no futura, monto mínimo) se miran
solo si el movimiento resultante queda con 2 o más. Descartado: rechazar 1 en un confirmado, que
obligaría al front a no mandar el campo según el estado.

### Las reglas del parche, sobre el movimiento resultante

`ParcheDeMovimiento.aplicar` ya arma el movimiento resultante; la regla nueva se evalúa ahí, con la
cuenta de `ReferenciasDelUsuario` (tiene todas las del usuario, activas o no) y la unidad mínima de la
moneda de la cuenta. Para eso `TransactionUseCase` recibe `CurrencyQueryPort`. Un parche que no trae
`plannedInstallmentCount` hereda el que tenía el pendiente, de modo que cambiar la cuenta a una de
ahorros, el tipo, la fecha o el monto lo valida igual. El error va con los demás de la misma pasada.

### El cálculo del plan se comparte, sin puerto nuevo

`PlanDeCompra` sale de `InstallmentPurchaseUseCase` a una clase del paquete `application/usecase`,
como `ReferenciasDelUsuario` y `AprobacionDePendientes`, con un segundo constructor estático para un
pendiente: la tarjeta, la moneda, la zona y el instante ya resueltos, sin las validaciones de `preparar`
(las garantizó el `PATCH`, salvo los días de la tarjeta, que se revisan al aprobar). También arma la
compra y sus cuotas, lo que hoy hace `create` con `movimiento(...)`. Descartado: llamar a
`InstallmentPurchasePort.create` desde la aprobación, porque crea la cuota 1 con un id nuevo y en su
propia transacción, y un puerto de entrada nuevo para algo que no es un endpoint ni lo usa otro módulo.

Las cuotas 2 a N llevan el `origin` del pendiente (`TELEGRAM` si vino del bot); el grupo y las notas
quedan solo en la cuota 1, que es el movimiento del pendiente. Lo decidió el usuario el 06-11-2026, al
implementar. Descartado `WEB`, como en el alta: una compra que nació en el chat mostraría sus cuotas
siguientes como hechas en la web.

### La conversión vive en `TransactionRepositoryPort.confirmAll`

El grupo ya es todo o nada dentro de `confirmAll`. Su firma pasa a
`confirmAll(List<UUID> ids, List<PendingInstallmentPurchase> compras, UUID userId)`: en una transacción
confirma los `ids` sin cuotas y, por cada compra, inserta la compra, convierte el pendiente en la cuota 1
y agrega las demás cuotas. Si alguna fila ya no era un pendiente, deshace todo y devuelve `false`, como
hoy. Aprobar uno con cuotas llama a `confirmAll(List.of(), List.of(compra), userId)`; el lote, una
llamada por cada pendiente con cuotas, y `false` sale en `failed` con `NOT_FOUND` en `id`, como un
pendiente que otra petición aprobó en medio. Los demás siguen con `confirm` y `confirmPendingIn`.

El INSERT de la compra pasa de `InstallmentPurchaseR2dbcAdapter` a un helper del paquete de
persistencia (`FilaDeCompra`) que usan los dos adapters. Descartado: que `TransactionR2dbcAdapter`
dependa de `InstallmentPurchaseRepositoryPort`, que ya depende de `TransactionRepositoryPort` (ciclo
de beans), y anidar `confirmAll` dentro de otra transacción, porque su `onErrorResume` traga el error
que tendría que deshacer la de afuera.

`PendingInstallmentPurchase` es un record de `domain/model`: la compra, la cuota 1 ya armada y las
demás cuotas.

### El UPDATE que convierte el pendiente

`CONVERTIR_EN_CUOTA` pone `status = 'CONFIRMED'`, el `amount` y el `occurred_at` de la cuota 1,
`installment_purchase_id`, `installment_number = 1`, `installment_principal` y
`planned_installment_count = NULL`, con `WHERE id = :id AND user_id = :userId AND status = 'PENDING'
AND amount = :pendingAmount AND occurred_at = :pendingOccurredAt AND planned_installment_count =
:pendingCount`: los tres últimos son los del pendiente que se leyó para calcular el plan, de modo que
un PATCH concurrente que cambie monto, fecha o cuotas deja cero filas (`GrupoCambiado` → `false`, el
mismo 404 de la carrera) en vez de convertir con un plan viejo. El trigger aplica la fila como en cualquier aprobación (la
cuota 1 suele quedar programada) y `trg_transactions_usd_equivalent` recalcula `amount_base` con la
fecha nueva. Si el pendiente se convirtió de otra moneda, `original_amount` y
`original_currency_code` quedan en `NULL`: describían el total y la fila pasa a ser una cuota.
Descartado conservarlos: la cuota mostraría como original el total de la compra.

### La respuesta de aprobar se arma en memoria

Como hoy, la respuesta no relee la base: para un pendiente con cuotas se usa la cuota 1 de
`PendingInstallmentPurchase`, con su `InstallmentRef`, en el lugar del pendiente. `GruposDelBotAdapter`
solo cuenta lo que devuelve `approveGroup`, así que el bot sigue contando uno por pendiente.

### El 409 por los días de la tarjeta, en `AprobacionDePendientes`

`deEstado` agrega `INVALID_STATE` en `plannedInstallmentCount` si el pendiente tiene 2 cuotas o más y
su cuenta (cargada, activa) no tiene `statementDay` o `paymentDueDay`. Así sale junto con los de cuenta
y categoría, con el prefijo `[i].` en el grupo y dentro de `failed` en el lote, sin código nuevo para
cada camino. Por la API no se le pueden quitar los días a una tarjeta: el caso se siembra en
`test-data.sql`.

La moneda de la tarjeta desactivada después del `PATCH` sale igual, con `error.cuenta.moneda-inactiva`:
lo encontró la revisión de código (sin la regla, aprobar daba 500 y abortaba el lote entero).
`AprobacionDePendientes` recibe las monedas activas, que solo se leen si algún pendiente tiene cuotas.

### Bruno: un usuario sembrado propio

`bruno/pending-installments/` corre con `pendientes-cuotas@financeapp.local`, sembrado en
`test-data.sql` con su Visa (corte 20, pago 5, tasa 2), una tarjeta sin día de corte, una cuenta de
ahorros y sus pendientes. Aprobar crea compras y mueve el cupo: con el usuario de `installments/` las
listas de esa carpeta cambiarían según el orden. Por la API no se crean pendientes en la moneda de la
cuenta, así que se siembran. La carpeta modifica datos sembrados y entra en la lista de `AGENTS.md`.

## Risks / Trade-offs

- [Ítem 1 del riesgo: columna nueva por `update/`] → aditiva, nullable, sin default ni reescritura de
  filas; la restricción vale para las existentes (todas `NULL`). Se aplica en Neon antes de desplegar.
- [Ítem 3: campo nuevo en el `PATCH` y respuesta distinta al aprobar] → el campo es opcional y nuevo;
  la respuesta solo cambia para un pendiente con cuotas, que hoy no existe.
- [Ítem 4: la compra y la conversión en la misma transacción] → todo dentro de `confirmAll`, con la
  conversión filtrada por `status = 'PENDING'`; cero filas deshace la compra.
- [Cambiar la forma de `Transaction` toca muchos constructores] → mecánico; el compilador los
  encuentra.
