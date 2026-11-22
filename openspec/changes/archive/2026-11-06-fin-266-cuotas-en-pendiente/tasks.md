# Tasks

Catálogo de esta implementación (paquete base `core/`, tests en el mismo paquete bajo `src/test/java`):

- `domain/model/Transaction` (`:18-38`): componente nuevo `Integer plannedInstallmentCount`, al final.
- `domain/model/PendingInstallmentPurchase`: record nuevo `InstallmentPurchase compra`,
  `Transaction cuotaUno`, `List<Transaction> demas`.
- `application/usecase/PlanDeCompra`: el record privado de `InstallmentPurchaseUseCase.java:170-229`
  pasado a clase del paquete, más `desdePendiente(...)` y el armado de la compra y sus cuotas
  (`design.md`, *El cálculo del plan se comparte*).
- `domain/port/out/TransactionRepositoryPort.confirmAll` (`:75`):
  `Mono<Boolean> confirmAll(List<UUID> ids, List<PendingInstallmentPurchase> compras, UUID userId)`.
- `infrastructure/adapter/out/persistence/FilaDeCompra`: helper con el `INSERTAR` de
  `InstallmentPurchaseR2dbcAdapter.java:35` y su bind (`:120-131`), usado por los dos adapters.
- Claves nuevas en `messages.properties` y `messages_en.properties`:
  `error.cuotas-planeadas.solo-gasto-pendiente`, `error.cuotas-planeadas.fecha-futura` y
  `error.cuotas-planeadas.tarjeta-sin-dias` (409 al aprobar); para cuenta que no es tarjeta, tarjeta
  sin días en el `PATCH` y monto mínimo se reusan `error.cuotas.solo-tarjeta`,
  `error.cuotas.tarjeta-sin-dias` y `error.compra.monto-minimo` (`messages.properties:48-49`, `:66`),
  todas con field `plannedInstallmentCount`.

## 1. La columna y los datos de prueba

Skills: `base-de-datos`.

- [x] 1.1 `docs/database/update/20261106_01_cuotas_en_pendiente.sql`, con el encabezado de
  `20261102_01_formatos_del_usuario.sql`: `ALTER TABLE finance.transactions ADD COLUMN
  planned_installment_count SMALLINT` y `ADD CONSTRAINT ck_transactions_planned_installments CHECK
  (planned_installment_count IS NULL OR (status = 'PENDING' AND type = 'EXPENSE' AND
  planned_installment_count BETWEEN 2 AND 48))`, su `COMMENT`, el rollback, «reinicia los datos de la
  base local» y «en Neon, antes de desplegar la app; aditivo, no reescribe filas». **Riesgo ítem 1.**
  Lo mismo en `docs/database/schema.sql` (columna tras `group_id`, `:591`; restricción tras
  `ck_transactions_original`, `:627`; comentario tras `:648`). Se verifica con la comparación de
  esquemas de `docs/database/modelo-datos.md#comprobar-que-schemasql-y-update-no-han-divergido`.
- [x] 1.2 `docs/database/modelo-datos.md`: en *Movimientos pendientes* (`:266`) y *Compras en cuotas*
  (`:450`), el número de cuotas del pendiente, por qué se guarda ahí y no se crea la compra (el cupo no
  se mueve hasta confirmar; se descartó una tabla aparte) y que aprobar lo convierte en la cuota 1 con
  el mismo id, con `original_amount` en `NULL` (`design.md`). Columna en el diagrama si la tabla la
  lista. Se verifica leyendo las dos secciones contra el issue.
- [x] 1.3 `docs/database/test-data.sql`: bloque nuevo, tras el del usuario `cuotas` (`:595-640`), con
  `pendientes-cuotas@financeapp.local` (misma clave, `America/Bogota`), sus categorías de semilla,
  `Visa` (CREDIT COP, cupo 5.000.000, corte 20, pago 5, tasa 2), `Visa sin corte` (sin
  `statement_day`), `Ahorros` (SAVINGS con 1.000.000) y pendientes con grupo, con ids fijos libres
  (los de cuentas siguen a `20000000-0000-7000-8000-000000000027`): `p_tres` (gasto 300000 Visa,
  ayer, sin cuotas); `p_lote_cuotas` (300000 Visa, ayer, 3 cuotas) y `p_lote_normal` (50000 Visa,
  ayer) en grupos distintos; grupo `g_cuotas` con `p_grupo_cuotas` (300000 Visa, 3 cuotas) y
  `p_grupo_normal` (40000 Visa); `p_sin_corte` (3 cuotas en `Visa sin corte`, grupo `g_sin_corte`,
  primero) y `p_sin_corte_otro` (Visa, mismo grupo); `p_rechazo` (Visa, 3 cuotas); `p_ahorros`
  (Ahorros); `p_futuro` (Visa, mañana); `p_ingreso` (INCOME en Ahorros); `p_dos_pesos` (2 COP, Visa);
  `p_sin_corte_libre` (`Visa sin corte`, sin cuotas); `p_cambiar` (Visa, 3 cuotas, para los
  parches que lo dejan fuera de las reglas) y un gasto confirmado en Visa. Se verifica cargando `cargar-datos-local.sql` sin errores y con
  `docs/database/check-saldos.sql` vacío.

## 2. El campo en el modelo y en la respuesta

Skills: `java-architect`, `bruno-cli`.

- [x] 2.1 Bruno primero, fallando: carpeta nueva `bruno/pending-installments/` con `folder.yml`
  (seq 26, bearer `{{tokenPendientesCuotas}}`, `docs:` del usuario, lo sembrado y que necesita
  `test-data.sql` recién cargado), `login.yml` (seq 1: token, los ids sembrados y las fechas esperadas
  de las cuotas con la regla de `bruno/installments/login.yml:50-53` aplicada a ayer) y
  `listar-pendientes.yml` (`GET /api/transactions/pending`: `p_lote_cuotas` con
  `plannedInstallmentCount` 3 y `p_tres` con `null`). Cubre *Pendiente con cuotas en la lista*. Se
  verifica con `verificar-bruno.ps1 -RecargarDatos -Objetivo pending-installments` en rojo por el
  campo.
- [x] 2.2 `TransactionResponseTest` (o el test del DTO que exista en `infrastructure/adapter/in/web/dto`)
  primero: `plannedInstallmentCount` sale del dominio, `null` en un confirmado. Agregar el componente a
  `Transaction` y pasar `null` en cada `new Transaction(` de `main`: `AprobacionDePendientes:108`,
  `Borrador:39`, `CreateTransactionsUseCase:194`, `InstallmentPurchaseUseCase:124`, `PartesDelAlta:38`,
  `PendingApprovalUseCase:139,161`, `TransactionUseCase:211`, `ValidacionDelLote:120`,
  `Recurrence.java:73`, `TransactionR2dbcAdapter:591`; y en tests: `TransactionMother` (`:108-217`,
  con un `conCuotasPlaneadas(int)`), `TransactionUseCaseTest`, `PendingApprovalUseCaseTest`,
  `AprobacionDePendientesTest`, `RecurrenceTest`, `TransactionControllerTest`,
  `PendingApprovalControllerTest` y `puente/PendienteDelAsistenteAdapterTest:67`. `AprobacionDePendientes.confirmado`
  (`:107-112`) conserva el valor. `TransactionResponse` (`:19-41`, `from()` `:43-67`) agrega
  `Integer plannedInstallmentCount` tras `installment`. Se verifica con
  `.\gradlew.bat test --tests "*TransactionResponse*" --tests "*TransactionControllerTest*"`.
- [x] 2.3 `TransactionR2dbcAdapter`: `planned_installment_count` en `COLUMNAS` (`:57-62`), en
  `toDomain` (`:590-612`, `Short` a `Integer`), en `INSERTAR` (`:36-46`, bind `:548-555`) y en
  `ACTUALIZAR` (`:110-123`). Sin test de suite (`AGENTS.md`, persistencia): se verifica con
  `listar-pendientes.yml` en verde. Un test de `CreateTransactionsUseCaseTest` comprueba que el alta
  deja el campo en `null` aunque el cuerpo lo traiga (*Alta con cuotas en el cuerpo*), y el request
  `bruno/pending-installments/alta-con-cuotas.yml` (POST de un gasto con `"plannedInstallmentCount": 3`,
  201 con `null`).

## 3. El parche

Skills: `java-architect`, `bruno-cli`.

- [x] 3.1 Bruno primero, fallando, en `bruno/pending-installments/`: `parche-tres-cuotas.yml`
  (`p_tres` a 3: 200, `PENDING`, 3) seguido de `cuentas-tras-parche.yml` (`currentBalance` y
  `availableCredit` de Visa sin cambio); `parche-cuotas-en-null.yml` (`description` y
  `plannedInstallmentCount: null` sobre `p_tres`: sigue en 3); `parche-volver-a-una.yml` (`p_rechazo`
  a 1 → `null`, y otro a 3 para dejarlo como estaba); `parche-una-en-confirmado.yml`;
  `parche-cero-cuotas.yml` y `parche-49-cuotas.yml`; `parche-confirmado.yml`, `parche-ingreso.yml`,
  `parche-ahorros.yml`, `parche-sin-corte.yml` (3 cuotas sobre `p_sin_corte_libre`),
  `parche-futuro.yml`, `parche-dos-pesos.yml`; sobre `p_cambiar`: `parche-cambiar-cuenta.yml`,
  `parche-a-ingreso.yml`, `parche-a-futuro.yml` (400 y `pendientes-tras-rechazos.yml` lo muestra
  igual) y `parche-cambiar-cuenta-y-una.yml` (200 con Ahorros y `null`). El pendiente compartido
  (409 en `status`) lo cubre el test de 3.3: el usuario no tiene compartidos. Todos 400 `VALIDATION_ERROR` en
  `plannedInstallmentCount` salvo los indicados. Se verifica con
  `verificar-bruno.ps1 -RecargarDatos -Objetivo pending-installments` en rojo.
- [x] 3.2 `UpdateTransactionRequestTest` primero: 0 y 49 dan error en `plannedInstallmentCount`; 1 y
  48 pasan; `{"plannedInstallmentCount": 3}` solo no es un parche vacío. `UpdateTransactionRequest`
  (`:25-54`): `@Min(1) @Max(48) Integer plannedInstallmentCount`, en `sinCambios()` (`:57`) y en
  `toCommand()` (`:63`); `UpdateTransactionCommand` (`:9-17`) gana el campo. Se verifica con
  `.\gradlew.bat test --tests "*UpdateTransactionRequestTest*"`.
- [x] 3.3 `TransactionUseCaseTest`, `@Nested Actualizar` (`:127`), primero, un test por escenario de
  *Cuotas de un gasto pendiente* y *Validación de las cuotas de un pendiente*: guarda 3; 1 guarda
  `null` y no evalúa reglas (también en un confirmado y al cambiar a ahorros); `null` conserva; los
  400 en confirmado, ingreso, ahorros, tarjeta sin `statementDay`, sin `paymentDueDay`, fecha futura,
  monto menor en COP y en USD (unidad 0.01); heredado al cambiar cuenta, tipo, fecha y monto; el error
  sale junto con otro error del parche; el compartido sigue en 409 `status` sin mirar cuotas. En
  `ParcheDeMovimiento.aplicar` (`:167-219`): resolver el valor (parche, o el del pendiente si no
  viene; 1 → `null`) y, con 2 o más, validar sobre el movimiento resultante con la cuenta de
  `ReferenciasDelUsuario` (método nuevo `cuenta(UUID)` si no hay uno) y la moneda;
  `TransactionUseCase` recibe `CurrencyQueryPort monedas` (`:41-46`). Pasar el valor al
  `new Transaction(` de `:211`. Claves nuevas en los dos `messages*.properties`. Se verifica con
  `.\gradlew.bat test --tests "*TransactionUseCaseTest*"` y los requests de 3.1 en verde.
- [x] 3.4 `TransactionControllerTest` (PATCH, `:388-525`): `plannedInstallmentCount` llega al
  `UpdateTransactionCommand` y 0 es 400 en el campo sin llamar al caso de uso. Se verifica con
  `.\gradlew.bat test --tests "*TransactionControllerTest*"`.

## 4. La compra que nace de un pendiente

Skills: `java-architect`.

- [x] 4.1 `PlanDeCompraTest` primero (o los casos en `InstallmentPurchaseUseCaseTest` si el plan no se
  prueba aparte): un pendiente de 300000 a 3 en una tarjeta corte 20, pago 5, tasa 2, de ayer en
  Bogotá, da la compra (cuenta, categoría, total, descripción, `purchaseDate` el día local de
  `occurredAt`, tasa 2) y la cuota 1 con el id del pendiente, `CONFIRMED`, su `amount`, su `dueAt`,
  `InstallmentRef(compra, 1, 3, capital)`, `plannedInstallmentCount` `null`, `original` `null`,
  conservando origen, grupo y notas; las cuotas 2 y 3 con ids nuevos, como el alta. Sacar el record de
  `InstallmentPurchaseUseCase.java:170-229` a `application/usecase/PlanDeCompra.java` (Write del
  bloque y Edit que lo quita), con `movimiento(...)` (`:123-128`) y el armado de `create` (`:77-87`)
  como métodos del plan; `create` queda igual por fuera. Se verifica con
  `.\gradlew.bat test --tests "*PlanDeCompraTest*" --tests "*InstallmentPurchaseUseCaseTest*"`
  (los de hoy siguen verdes).
- [x] 4.2 `PendingInstallmentPurchase` en `domain/model`. `TransactionRepositoryPort.confirmAll` con la
  firma nueva; `PendingApprovalUseCase.approveGroup` (`:314-325`) le pasa `List.of()` mientras el grupo
  5 no lo cambia. `FilaDeCompra` con el INSERT, y `InstallmentPurchaseR2dbcAdapter.save` (`:120-136`)
  lo usa. En `TransactionR2dbcAdapter.confirmAll` (`:429-437`): dentro de la misma
  `transaccion::transactional`, `CONFIRMAR_VARIOS` solo si `ids` no está vacío, y por cada compra
  `FilaDeCompra`, `CONVERTIR_EN_CUOTA` (SQL de `design.md`) y `saveAll(demas)`; cualquier conteo de
  filas distinto del esperado lanza `GrupoCambiado` y devuelve `false`. **Riesgo ítem 4.** Sin test de
  suite (persistencia): se verifica con los requests del grupo 5.
- [x] 4.3 Las cuotas 2 a N llevan el `origin` del pendiente (`design.md`, *El cálculo del plan se
  comparte*; escenario *Las cuotas de un pendiente del bot*). `PlanDeCompraTest` primero: un pendiente
  `TELEGRAM` a 3 da las cuotas 2 y 3 con `TELEGRAM`, sin grupo ni notas. Ajustar
  `PlanDeCompra.desdePendiente`; el alta (`create`) sigue con `WEB`. Si algún pendiente sembrado de
  `pending-installments` ya tiene un origen distinto de `WEB`, `cuotas-del-pendiente.yml` comprueba el
  `origin` de las tres cuotas. Se verifica con `.\gradlew.bat test --tests "*PlanDeCompraTest*"
  --tests "*InstallmentPurchaseUseCaseTest*"`.

## 5. Aprobar

Skills: `java-architect`, `bruno-cli`.

- [x] 5.1 Bruno primero, fallando, en `bruno/pending-installments/`: `aprobar-tres-cuotas.yml`
  (`p_tres`: 200, mismo id, `CONFIRMED`, `installment` `{purchaseId, 1, 3}`, `plannedInstallmentCount`
  `null`, `amount` 106000 y `occurredAt` de la cuota 1) y `compras-tras-aprobar.yml`
  (`GET /api/installment-purchases`: la compra de 300000 a 3, tasa 2, `purchaseDate` ayer,
  `nextInstallment.transactionId` el id de `p_tres`) y `cuentas-tras-aprobar.yml` (`availableCredit`
  de Visa 300000 menos); `aprobar-lote.yml` (`p_lote_cuotas` y `p_lote_normal`: los dos en `approved`,
  el primero como cuota 1); `aprobar-grupo.yml` (`g_cuotas`: dos movimientos en orden, el primero como
  cuota 1); `aprobar-sin-corte.yml` (`p_sin_corte`: 409 `INVALID_STATE` en `plannedInstallmentCount`),
  `aprobar-grupo-sin-corte.yml` (`g_sin_corte`: 409 en `[0].plannedInstallmentCount` y ninguno
  confirmado), después `aprobar-lote-sin-corte.yml` (`p_sin_corte` y `p_sin_corte_otro`: el segundo en
  `approved`, el primero en `failed`) y `pendientes-tras-sin-corte.yml` (`p_sin_corte` sigue con 3);
  `rechazar-con-cuotas.yml` (`p_rechazo`: 204) y `compras-tras-rechazar.yml` (ninguna compra nueva);
  `cancelar-compra-de-pendiente.yml` (`DELETE` de la compra de `p_tres`: 204 y la cuota 1 desaparece si
  su fecha no llegó). Ajustar 1.3 si un orden de grupos lo pide. Se verifica con
  `verificar-bruno.ps1 -RecargarDatos -Objetivo pending-installments` en rojo.
- [x] 5.2 `AprobacionDePendientesTest` primero: con 3 cuotas y la cuenta sin `statementDay` o sin
  `paymentDueDay`, `exigir` lanza `INVALID_STATE` en `plannedInstallmentCount` junto con el de una
  categoría borrada; `exigirGrupo` lo indexa `[i].`; `enOrden` lo deja en el `failed` del pendiente y
  aprueba el siguiente. En `deEstado`, la regla nueva. Se verifica con
  `.\gradlew.bat test --tests "*AprobacionDePendientesTest*"`.
- [x] 5.3 `PendingApprovalUseCaseTest` primero: `Aprobar` (`:121`), un pendiente con cuotas llama a
  `confirmAll(List.of(), [compra], user)` y responde la cuota 1; `false` es 404 como hoy; sin cuotas
  sigue por `confirm`. `AprobarLote` (`:714`): el de cuotas por `confirmAll` y los demás por
  `confirmPendingIn`, en el orden de la petición; `false` sale en `failed` con `NOT_FOUND` en `id`.
  `AprobarGrupo` (`:869`): una sola `confirmAll` con los ids sin cuotas y las compras; la respuesta en
  orden con la cuota 1 en su lugar. `Rechazar` (`:577`): un pendiente con cuotas se borra con
  `deletePending` y no toca compras. En `PendingApprovalUseCase`: `comoEsta` (`:73-79`),
  `approveBatch`/`confirmPendingIn` (`:218-271`, `resultadoDelLote` `:273-290`) y `approveGroup`
  (`:314-325`) arman el `PlanDeCompra.desdePendiente` de cada pendiente con 2 o más cuotas con la
  tarjeta (de `cuentas`), la moneda (`monedas`), la zona (`ZonaDelUsuario.de`, con
  `UserRepositoryPort usuarios` nuevo en los campos `:48-56`) y `clock.instant()`. Un pendiente con
  cuotas no tiene la rama `conLaEleccion` (`:101-126`): tiene cuenta. Se verifica con
  `.\gradlew.bat test --tests "*PendingApprovalUseCaseTest*"` y los requests de 5.1 en verde.
- [x] 5.4 `PendingApprovalControllerTest` (`:88-409`): la respuesta de aprobar trae `installment` y
  `plannedInstallmentCount` del dominio, y un `INVALID_STATE` en `plannedInstallmentCount` sale como 409
  con ese `field`. `puente/GruposDelBotAdapterTest`, si existe, sigue contando uno por pendiente. Se
  verifica con `.\gradlew.bat test --tests "*PendingApprovalControllerTest*" --tests "*GruposDelBot*"`.

## 6. Contrato y colección personal

Sin skills.

- [x] 6.1 `docs/api/transacciones.md`: fila de `plannedInstallmentCount` en el parche (`:199-210`) con
  sus reglas y la del 1; párrafo del campo en la respuesta, junto a `installment` (`:159-161`), y el
  ejemplo de `:105` con el campo; en aprobar (`:312`), el grupo (`:352`) y el lote (`:398`), qué
  devuelve un pendiente con cuotas y el 409 en `plannedInstallmentCount` en las tres tablas de errores.
  `docs/api/cuotas.md` (`:6-46`): la compra también nace al aprobar un pendiente con cuotas, con el
  enlace. `docs/api/contrato-api.md:42`: la fila del `PATCH` nombra las cuotas de un pendiente.
  Se verifica contrastando con las deltas de `transacciones` y `cuotas`.
- [x] 6.2 `AGENTS.md`, *Base de datos*: `pending-installments/` en la lista de carpetas que solo pasan
  con `test-data.sql` recién cargado. Se verifica con `Grep` de `pending-installments` en `AGENTS.md`.
- [x] 6.3 Replicar en `bruno-personal/`, sin ejecutarlo, el campo nuevo del `PATCH` de transacciones
  (un request de ejemplo con `plannedInstallmentCount` junto al `PATCH` que exista). Esa colección está
  fuera de git: se ubica con `Grep` de `transactions/` en `bruno-personal/`; si la lectura se deniega,
  se reporta para que lo haga el usuario.

## 7. Verificación

- [x] 7.1 `.\gradlew.bat build` en verde con el conteo de tests y la cobertura (85 % línea, 90 % rama).
- [x] 7.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde (todas
  las carpetas, `check-saldos.sql` y `check-refresh-tokens.sql` incluidos), con el conteo de requests.
