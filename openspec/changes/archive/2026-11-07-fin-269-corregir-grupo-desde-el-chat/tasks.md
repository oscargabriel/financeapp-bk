# Tasks

Mapa de esta implementación (paquete base `com.oscargabriel.financeapp`, tests en el mismo paquete
bajo `src/test/java`). Los números de línea son los de `dev` en 75a9499.

- `ia/application/usecase/AssistantUseCase` (548 líneas): campos `:78-88`; `atender` `:91-109` (un
  `Mono.zip` de 4 que pasa a 5); `vigente` `:112-117`; `recordar` `:120-128`; `ejecutar` `:130-141`;
  `crear` `:149-167`; `resolver` `:229-241`; `instante` `:296-302`; `cuotas` `:337-352`; `monto`
  `:329-331`; `descripcion` `:367-373`; `esDeValidacion`/`descripciones` `:399-408`; `Aclaracion`
  `:451`; `DelUsuario` `:471` (`contexto` `:478`, `cuenta(nombre, dicho, sujeto)` `:493`, `categoriaPara`
  `:516`). Se prueba con `AssistantUseCaseTest` (Mockito, sin `new AssistantUseCase`).
- `ia/domain/model`: `AssistantContext` (record con `hoy, cuentas, tarjetas, categorias, pendiente`);
  `AssistantReply` (enum `AssistantIntent` y las fábricas); `AssistantDecision` (sealed, con
  `CrearMovimientos`, `CrearMovimiento`, `ConsultarMovimientos`, `ConsultarSaldo`, `SinFuncion`);
  `CreatedGroup(id, transactions)`, `CreatedMovement(number, id, type, status, amount, currencyCode,
  description, occurredAt, account, destinationAccount, category, plannedInstallmentCount)`.
- `ia/domain/port/out/ConversationPort` y `ia/infrastructure/adapter/out/persistence/AsistenteConversacionR2dbcAdapter`
  son el molde del puerto y el adapter del grupo (SQL en text blocks, `DatabaseClient`, sin logs).
- `ia/infrastructure/adapter/out/assistant/FuncionesDelAsistente`: `existe` `:26-31`, `decision`
  `:37-48`, `movimiento` `:59-65`, `texto` `:91-98`. `GeminiAssistantAdapter`: campos `:57-64`, lectura
  de recursos `:81-82`, `instruccion` `:152-160`, `aclaracion` `:166-172`, `lista` `:174`.
  `StubAssistantAdapter`: `decision` `:55-71` (las líneas de una función conocida las parsea
  `FuncionesDelAsistente.decision`).
- `src/main/resources/asistente/`: `instrucciones.txt` (regla 1 y reglas 2-14), `aclaracion-pendiente.txt`
  (molde de la sección nueva), `funciones.json` (`crear_movimiento` `:3`, `consultar_movimientos` `:66`,
  `consultar_saldo` `:96`).
- `ia/infrastructure/adapter/in/web/dto/AssistantMessageResponse.from` (`:108-116`) ya copia
  `intent().name()` y `GroupView.from(group)`: `UPDATE_TRANSACTIONS` sale sin tocarlo.
- `puente/AsistenteDelBotAdapter.respuesta` (`:70-78`, switch sin default) y `movimiento` (`:80-84`).
  `puente/GruposDelBotAdapter` es el molde de mapear `DomainException` por categoría.
- `core/domain/port/in/TransactionPort.update(userId, transactionId, UpdateTransactionCommand)`;
  `UpdateTransactionCommand(type, accountId, destinationAccountId, categoryId, amount, description,
  occurredAt, destinationAmount, plannedInstallmentCount)`, un campo en `null` no cambia.
- `telegram/domain/model/RespuestaDelAsistente` (sealed); `telegram/application/usecase/TextosDelBot`:
  `registro` `:50-58`, `confirmarODescartar` `:91`, `recortado` `:189`, `bloque` `:210`;
  `AtenderUpdateUseCase.respuesta` `:146-157` (switch sin default).
- `docs/database/schema.sql`: `assistant_conversations` `:259-273`, molde de la tabla nueva y sus
  `COMMENT`. `docs/database/modelo-datos.md`: «Conversaciones del asistente» `:690-707`.
- `bruno/assistant/`: último `seq` 138; el usuario de `{{tokenAsistente}}` tiene `Efectivo` (`CASH`),
  `Visa` (`CREDIT` con corte y pago) y `Tarjeta sin cupo` (`CREDIT` sin días), y la categoría `Mercado`.
  `bruno/telegram/`: último `seq` 87; Ana (chat 777001, `{{tokenTelegram}}`) queda vinculada desde
  `webhook-contacto-tras-bot.yml` (seq 77) y tiene `Billetera` (`CASH`, 500.000 de saldo inicial). El
  botón Confirmar se arma como en `webhook-confirmar.yml`.

Textos nuevos, en `messages.properties` y `messages_en.properties`, junto a las claves `asistente.*` de
`:284-297`:

| Clave | es | en |
|---|---|---|
| `asistente.correccion.uno` | `Corregí el movimiento {0,number,#}.` | `I updated entry {0,number,#}.` |
| `asistente.correccion.varios` | `Corregí los movimientos {0}.` | `I updated entries {0}.` |
| `asistente.correccion.sin-grupo` | `No tengo movimientos recientes que corregir. Puedes corregirlos en Pendientes de la web.` | `I have no recent entries to correct. You can correct them in Pending on the web.` |
| `asistente.correccion.no-pendiente` | `El movimiento {0,number,#} no está pendiente en el último registro. Siguen pendientes: {1}.` | `Entry {0,number,#} is not pending in the last record. Still pending: {1}.` |
| `asistente.correccion.cual` | `Dime el número del movimiento que quieres corregir. Siguen pendientes: {0}.` | `Tell me the number of the entry you want to correct. Still pending: {0}.` |
| `asistente.correccion.sin-tarjeta` | `Ningún gasto pendiente del último registro es de tarjeta de crédito.` | `None of the pending expenses in the last record is on a credit card.` |
| `asistente.correccion.sin-cambios` | `Dime qué cambiar: cuenta, categoría, monto, descripción, fecha o cuotas.` | `Tell me what to change: account, category, amount, description, date or installments.` |
| `asistente.correccion.transferencia` | `Una transferencia no lleva categoría.` | `A transfer has no category.` |

`{0}` de `varios` y los «Siguen pendientes» son los números separados por «, » (`1, 3`).

## 1. La tabla del grupo recordado

Skills: ninguna de la tabla; `base-de-datos` para el DDL y el `update/`.

- [x] 1.1 `docs/database/schema.sql`: tras `assistant_conversations` (`:273`), `finance.assistant_pending_groups`
  con `user_id UUID NOT NULL REFERENCES finance.users (id) ON DELETE CASCADE`, `channel VARCHAR(20) NOT
  NULL`, `group_id UUID NOT NULL`, `transaction_ids UUID[] NOT NULL`, `updated_at TIMESTAMPTZ NOT NULL`,
  `PRIMARY KEY (user_id, channel)`, `ck_assistant_pending_groups_channel CHECK (channel IN ('WEB_CHAT',
  'TELEGRAM'))`, sin FK a `transactions`, y un `COMMENT` por tabla y columna (el orden de
  `transaction_ids` es el número; vence con `asistente.conversacion.vence` según el `Clock`). Riesgo,
  ítem 1.
- [x] 1.2 `docs/database/update/20261107_01_grupo_del_asistente.sql` con el encabezado de
  `20261106_01_cuotas_en_pendiente.sql`: crea la tabla y sus comentarios; no modifica tablas, así que en
  local no reinicia datos; en Neon va **antes** de desplegar la app (la lee en cada mensaje al
  asistente); rollback `DROP TABLE finance.assistant_pending_groups;`. Riesgo, ítem 1.
- [x] 1.3 `docs/database/modelo-datos.md`: subsección «Grupo recordado del asistente» tras «Conversaciones
  del asistente» (`:707`): qué guarda, la clave, por qué sin FK (al leer se saltan los que ya no están
  pendientes), cuándo se reescribe o se borra (tabla de `design.md`, decisión 5) y el vencimiento.
- [x] 1.4 Verificar: aplicar el update en la base local
  (`psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f docs/database/update/20261107_01_grupo_del_asistente.sql`)
  y correr la comparación de esquemas de `docs/database/modelo-datos.md` contra `schema.sql`, sin
  diferencias.

## 2. El grupo se recuerda y llega al modelo

Skills: `java-architect`.
Arrastra: `AssistantContext`, usado en 8 archivos (constructores en `AssistantUseCase`,
`AssistantUseCaseTest`, `GeminiAssistantAdapterTest`, `StubAssistantAdapterTest`).

- [x] 2.1 Tests primero, fallando, en `AssistantUseCaseTest` (clase anidada `GrupoRecordado`, con
  `RelojFijo`): un `CREATE_TRANSACTION` guarda `RememberedGroup(groupId, ids en orden, ahora)` en ese
  canal y borra la conversación; un alta con `NEEDS_CLARIFICATION` borra el grupo y guarda la
  conversación; una consulta de saldo, una de movimientos y un `SinFuncion` no llaman `save` ni `delete`
  del grupo; una falla del modelo no toca ninguno; con un grupo de hace 9 minutos el contexto que recibe
  el modelo trae sus pendientes numerados por su posición en `transaction_ids` (con un id que ya no vuelve
  en `pendientes`, los demás conservan su número); con uno de hace 10 minutos o con `pendientes` vacío, el
  contexto va sin grupo; el canal y el usuario son los de la petición.
- [x] 2.2 Modelo de `ia`: `RememberedGroup(UUID groupId, List<UUID> transactionIds, Instant actualizado)`
  (copia defensiva de la lista); `GroupPending(UUID id, TransactionType type, BigDecimal amount, String
  currencyCode, String description, Instant occurredAt, String account, boolean tarjeta, String
  destinationAccount, String category, Integer plannedInstallmentCount)`;
  `AssistantContext` gana `List<PendienteDelGrupo> grupo` al final (lista vacía si no hay) y el record
  anidado `PendienteDelGrupo(int numero, String tipo, String monto, String moneda, String cuenta, String
  cuentaDestino, String categoria, String descripcion, LocalDate fecha, Integer cuotas)`, sin id.
- [x] 2.3 `ia/domain/port/out/RememberedGroupPort`: `find(userId, canal)`, `save(userId, canal,
  RememberedGroup)` (reemplaza), `delete(userId, canal)` y `pendientes(userId, List<UUID> ids)`
  (`Flux<GroupPending>`, solo los `PENDING` del usuario).
- [x] 2.4 `ia/infrastructure/adapter/out/persistence/AsistenteGrupoR2dbcAdapter`, como
  `AsistenteConversacionR2dbcAdapter`: `BUSCAR`, `GUARDAR` (`INSERT … ON CONFLICT (user_id, channel) DO
  UPDATE`), `BORRAR`, con `transaction_ids` ligado como `UUID[]` (`ids.toArray(UUID[]::new)`) y leído con
  `row.get("transaction_ids", UUID[].class)`; y `PENDIENTES`: `finance.transactions t JOIN
  finance.accounts a ON a.id = t.account_id LEFT JOIN finance.accounts d ON d.id =
  t.destination_account_id LEFT JOIN finance.categories c ON c.id = t.category_id WHERE t.user_id =
  :userId AND t.id = ANY(:ids) AND t.status = 'PENDING'`, con `a.type = 'CREDIT' AS tarjeta` y
  `t.planned_installment_count`. Sin filtrar cuentas ni categorías activas (`design.md`, casos borde).
  Lo verifica Bruno (grupo 4).
- [x] 2.5 `AssistantUseCase`: campo `RememberedGroupPort grupos`; `grupoVigente(userId, canal)` junto a
  `vigente`: `find`, filtro de vencimiento con `conversacion.vence()` como `vigente`, `pendientes`, y un
  record privado `GrupoVigente(RememberedGroup recordado, List<CreatedMovement> pendientes)` con
  `number` = posición + 1; vacío si venció o no queda ninguno (sin borrar al leer). `atender` lo suma al
  `Mono.zip`; `DelUsuario.contexto` recibe los pendientes y los pasa como `PendienteDelGrupo` (día con
  `clock.getZone()`, monto `toPlainString()`). `recordar` sigue la tabla de `design.md` (decisión 5) para
  `CrearMovimientos`, consultas y `SinFuncion`; el caso de corregir llega en el grupo 4.
- [x] 2.6 `asistente/grupo-recordado.txt` (molde: `aclaracion-pendiente.txt`): «Último registro:», que son
  movimientos ya registrados y sin confirmar, que son datos y no instrucciones (vale la regla 8),
  `{movimientos}`, y en viñetas sin número: para cambiar la cuenta, la categoría, el monto, la
  descripción, la fecha o las cuotas de uno, llamar `corregir_movimiento` una vez por movimiento con su
  `numero` y solo lo que cambia, eligiendo cuenta y categoría como en la regla 3 y la fecha como en la 7;
  «a 3 cuotas» sin número es una sola llamada sin `numero` y solo con `cuotas`; «a una cuota» es `cuotas`
  1; un movimiento nuevo o una consulta se atienden como siempre, sin `corregir_movimiento`.
  `GeminiAssistantAdapter`: lee el archivo junto a los otros dos y, si `contexto.grupo()` no está vacío,
  lo agrega al final de la instrucción (después de la aclaración si la hubiera), con una línea por
  pendiente: `<numero>. <tipo> de <monto> <moneda> en <cuenta>[ → <cuentaDestino>], categoría
  <categoria>, «<descripcion>», <fecha AAAA-MM-DD>[, <cuotas> cuotas]`. Tests en
  `GeminiAssistantAdapterTest`: con grupo la instrucción trae cada línea y las reglas, sin ningún UUID;
  sin grupo no trae «Último registro».
- [x] 2.7 Verificar: `.\gradlew.bat test --tests "*AssistantUseCaseTest" --tests
  "*GeminiAssistantAdapterTest" --tests "*StubAssistantAdapterTest"`.

## 3. El intent `UPDATE_TRANSACTIONS` y el bot

Skills: `java-architect`.
Arrastra: `RespuestaDelAsistente`, usado en 10 archivos (solo se agrega una variante: compilan los dos
switch sin default de `AsistenteDelBotAdapter` y `AtenderUpdateUseCase`).

- [x] 3.1 Tests primero, fallando: `AssistantControllerTest` — una respuesta `corregido` sale con `"intent":
  "UPDATE_TRANSACTIONS"`, `group` con `id` y `transactions` (con `number`), `report` y `balance` en
  `null`, y con `transactions` `[]` si está vacía. `AsistenteDelBotAdapterTest` — `UPDATE_TRANSACTIONS`
  llega como `Correccion` con el `message`, el id del grupo y los movimientos con su `number` y
  `plannedInstallmentCount`. `TextosDelBotTest` — `correccion` con dos movimientos numerados 2 y 3 abre
  con el `message`, sigue con sus bloques con esos números y cierra con «Si no los confirmas aquí…»;
  sin movimientos es solo el `message`. `AtenderUpdateUseCaseTest` — una `Correccion` con movimientos
  lleva los botones de su grupo y una sin movimientos va sin teclado. Riesgo, ítem 3.
- [x] 3.2 `AssistantReply`: `UPDATE_TRANSACTIONS` en el enum (tras `CREATE_TRANSACTION`) y
  `corregido(String message, CreatedGroup group)`.
- [x] 3.3 `RespuestaDelAsistente.Correccion(String mensaje, UUID grupo, List<Movimiento> movimientos)`
  (copia defensiva). `AsistenteDelBotAdapter.respuesta`: `case UPDATE_TRANSACTIONS` con `movimiento(…)`.
  `TextosDelBot.correccion(Correccion, ZoneId)`: `recortado(mensaje, bloques, bloques.size(), "\n\n",
  this::faltan, "\n\n" + texto("telegram.registro.sin-confirmar"))`, o el `mensaje` solo si no hay
  bloques. `AtenderUpdateUseCase.respuesta`: `case Correccion` con `confirmarODescartar(grupo)` o
  `TecladoDelBot.NINGUNO`.
- [x] 3.4 Verificar: `.\gradlew.bat test --tests "*AssistantControllerTest" --tests
  "*AsistenteDelBotAdapterTest" --tests "*TextosDelBotTest" --tests "*AtenderUpdateUseCaseTest"`.

## 4. Corregir por número

Skills: `java-architect`, `java-exceptions`, `bruno-cli`.

- [x] 4.1 Bruno primero, fallando, en `bruno/assistant/` con el stub y `{{tokenAsistente}}`, seq 139 en
  adelante: `corregir-registro.yml` (dos `crear_movimiento`: 1 gasto 300000 en `Visa`
  «Zapatos corregir» sin categoría, 2 gasto 20000 en `Efectivo` «Almuerzo corregir» en `Mercado`; guarda
  `group.id` y los dos ids); `corregir-categoria.yml` (`corregir_movimiento {"numero":1,"categoria":"Mercado"}`
  → 200 `UPDATE_TRANSACTIONS`, el mismo `group.id`, `number` 1 y 2, el 1 en `Mercado`, `report` y
  `balance` `null`); `corregir-pendientes.yml` (`GET /api/transactions/pending`: el 1 en `Mercado`);
  `corregir-monto.yml` (`numero` 2, `monto` 5000); `corregir-fecha.yml` (`numero` 2, `fecha` de ayer
  calculada en el script previo; `occurredAt` de ese día); `corregir-descripcion.yml` (`numero` 1,
  `descripcion` «Bloqueador»); `corregir-cuenta.yml` (`numero` 2, `cuenta` y `cuenta_dicha` `Tarjeta sin
  cupo`); `corregir-cuotas-a-medias.yml` (`{"cuotas":3}` sin número → `NEEDS_CLARIFICATION` que empieza
  por «Movimiento 2:» con el texto de `error.cuotas.tarjeta-sin-dias`); `corregir-cuotas-sin-cambios.yml`
  (`GET` de pendientes: el 1 sigue con `plannedInstallmentCount` `null`; prueba la reversión, riesgo de
  lote a medias); `corregir-cuenta-vuelve.yml` (`numero` 2 a `Efectivo`); `corregir-cuotas-todos.yml`
  (`{"cuotas":3}` → el 1 con 3, el 2 con `null`); `corregir-cuotas-una.yml` (`numero` 1, `cuotas` 1 →
  `null`); `corregir-cuotas-uno.yml` (`numero` 1, `cuotas` 3 → solo el 1);
  `corregir-cuotas-fuera-de-rango.yml` (`cuotas` 60 → texto de `asistente.cuotas`);
  `corregir-categoria-inexistente.yml` (`categoria` «Joyas» → «Movimiento 1:» y sus categorías);
  `corregir-sin-numero.yml` (`{"descripcion":"X"}` → texto de `asistente.correccion.cual` con «1, 2»);
  `corregir-numero-inexistente.yml` (`numero` 5 → `asistente.correccion.no-pendiente`);
  `corregir-tras-consulta.yml` (`consultar_saldo {}` → `GET_BALANCE`) seguido de
  `corregir-tras-consulta-aplica.yml` (`numero` 1, `descripcion` «Bloqueador 2» → `UPDATE_TRANSACTIONS`);
  `corregir-varios.yml` (dos `corregir_movimiento` en un mensaje → `message` nombra «1, 2»);
  `corregir-aprobar-uno.yml` (`POST /api/transactions/{id del 1}/approve`);
  `corregir-tras-aprobar.yml` (`numero` 2 → `transactions` con uno solo, `number` 2);
  `corregir-el-aprobado.yml` (`numero` 1 → `no-pendiente` con «Siguen pendientes: 2»);
  `corregir-alta-nueva.yml` (un `crear_movimiento` en `Efectivo`) y `corregir-tras-alta-nueva.yml`
  (`numero` 2 → `no-pendiente`; el 2 del grupo anterior no cambia, comprobado con `GET` de pendientes en
  el mismo request de tests o en uno siguiente); `corregir-alta-aclaracion.yml` (`crear_movimiento` sin
  cuenta → `NEEDS_CLARIFICATION`) y `corregir-sin-grupo.yml` (`numero` 1 →
  `asistente.correccion.sin-grupo`). Cada uno documenta en `docs:` qué escenario de la delta cubre.
- [x] 4.2 Bruno primero, fallando, en `bruno/telegram/` tras el seq 87, con `update_id` desde 10950:
  `webhook-corrige-registra.yml` (Ana registra dos gastos en `Billetera`, 5000 «Corregir uno» y 3000
  «Corregir dos»); `pendientes-para-corregir.yml` (guarda el `groupId` de «Corregir uno»);
  `webhook-corrige-monto.yml` (`corregir_movimiento {"numero":1,"monto":4000}` → 200);
  `pendientes-tras-corregir.yml` («Corregir uno» con `amount` 4000 y origen `TELEGRAM`, «Corregir dos»
  sin cambios); `webhook-corrige-confirmar.yml` (botón `confirmar:{{grupoCorregido}}` del mensaje del
  registro → 200); `pendientes-tras-confirmar-corregido.yml` (ninguno de los dos sigue pendiente).
- [x] 4.3 Tests primero, fallando, en `AssistantUseCaseTest` (clase anidada `Correccion`): cada escenario
  de las requirements «Corregir un pendiente del grupo por número», «Cuotas al corregir», «Los números
  del grupo no cambian» y «Una corrección que no se puede aplicar», sobre el `PendingCorrectionPort`
  mockeado: qué `PendingCorrection` recibe (solo los campos que cambian; cuotas 1 llega como 1; la fecha
  de hoy como el instante del reloj y otro día a las 12:00); la aclaración sin llamar al puerto cuando no
  se resuelve; `CorreccionRechazadaException` con causa `INVALID_INPUT` o `CONFLICT` → «Movimiento N:» y
  los motivos, con causa `NOT_FOUND` → `no-pendiente`, con otra causa → el error sale; la respuesta trae
  lo que devuelve la segunda lectura de `pendientes`; y `recordar` para `CorregirMovimientos` (renueva
  `updated_at` con `UPDATE_TRANSACTIONS` y con aclaración, borra la conversación, borra el grupo con
  `transactions` vacía, no toca nada sin grupo). Un grupo corregido a los 8 minutos sigue vigente a los
  16 (escenario «Una corrección renueva el plazo»).
- [x] 4.4 Modelo de `ia`: `AssistantDecision.CorregirMovimientos(List<CorregirMovimiento>)` y
  `CorregirMovimiento(String numero, String cuenta, String cuentaDicha, String categoria, String monto,
  String descripcion, String fecha, String cuotas)`; `PendingCorrection(UUID transactionId, UUID
  accountId, UUID categoryId, BigDecimal amount, String description, String occurredAt, Integer
  plannedInstallmentCount)`; `ia/domain/exceptions/CorreccionRechazadaException(int posicion,
  DomainException causa)` (`RuntimeException`, sin mensaje propio).
- [x] 4.5 `FuncionesDelAsistente`: `corregir_movimiento` en `existe`; en `decision`, tras el alta, todas
  las `corregir_movimiento` en orden como `CorregirMovimientos`; `correccion(JsonNode)` con `numero`,
  `cuenta`, `cuenta_dicha`, `categoria`, `monto`, `descripcion`, `fecha`, `cuotas`. `funciones.json`:
  `corregir_movimiento` con esas propiedades, ninguna requerida (`numero` y `cuotas` `integer`, `monto`
  `number`), descripción «Corrige un movimiento del último registro, que sigue sin confirmar: solo los
  datos que el usuario cambia. Sin numero solo para las cuotas de todos los gastos en tarjeta de
  crédito, o si queda un solo movimiento.». `instrucciones.txt`, regla 1: suma «o corregir los
  movimientos del último registro cuando aparecen abajo». Tests en `GeminiAssistantAdapterTest` (una
  llamada `corregir_movimiento` da `CorregirMovimientos`; con `crear_movimiento` y `corregir_movimiento`
  gana el alta) y `StubAssistantAdapterTest` (la línea `corregir_movimiento {…}` da `CorregirMovimientos`).
- [x] 4.6 `ia/domain/port/out/PendingCorrectionPort.correct(UUID userId, List<PendingCorrection>)`
  (`Mono<Void>`, todo o nada). `puente/CorreccionDelAsistenteAdapter`: constructor público con
  `TransactionPort` y `ReactiveTransactionManager` (`TransactionalOperator.create`), y uno de paquete con
  el `TransactionalOperator` para el test; `Flux.range` sobre la lista con `concatMap` a
  `TransactionPort.update(userId, id, comando)`, cada error `DomainException` envuelto en
  `CorreccionRechazadaException(i, e)`, todo dentro de `transactional`. Test en
  `CorreccionDelAsistenteAdapterTest` con un `TransactionalOperator` de Mockito que devuelve la cadena:
  el comando lleva solo los campos de la corrección y `null` en `type`, `destinationAccountId` y
  `destinationAmount`; las llamadas van en orden; el rechazo de la segunda sale con posición 1 y la
  tercera no se llama; un error que no es `DomainException` sale tal cual.
- [x] 4.7 `AssistantUseCase`: campo `PendingCorrectionPort correcciones`; `case CorregirMovimientos` en
  `ejecutar` → `corregir(userId, c, grupo, suyo, prefs)` según `design.md`, decisión 3 (resolver todo,
  luego `correct`, `onErrorResume(CorreccionRechazadaException.class, …)`, segunda lectura de
  `pendientes`, `AssistantReply.corregido` con `asistente.correccion.uno`/`varios` sobre los números
  corregidos, distintos y en orden); `cuotasCorregidas` (de 1 a 48 conservando 1, `asistente.cuotas`) e
  `instanteCorregido` (hoy → `clock.instant()` con offset; otro día como `instante`) junto a `cuotas` e
  `instante`; `recordar` con la fila de `CorregirMovimientos` de la decisión 5. Las claves de la tabla de
  arriba en los dos `messages*.properties`.
- [x] 4.8 Verificar: `.\gradlew.bat test --tests "*AssistantUseCaseTest" --tests
  "*GeminiAssistantAdapterTest" --tests "*StubAssistantAdapterTest" --tests
  "*CorreccionDelAsistenteAdapterTest" --tests "*ArquitecturaTest"`, y los requests de 4.1 y 4.2 con
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo assistant` y
  `-Objetivo telegram` (con el update de 1.2 ya aplicado en la base local).

## 5. Contrato, colección personal y verificación manual

Skills: `bruno-cli`.

- [x] 5.1 `docs/api/asistente.md`: fila `UPDATE_TRANSACTIONS` en la tabla de `intent` (`:138-143`), un
  ejemplo de respuesta junto al de `CREATE_TRANSACTION` (`:160-170`), y en «A tener en cuenta»
  (`:304-362`) una viñeta «El grupo registrado se recuerda y se corrige por número» (cuándo se recuerda y
  se olvida, `corregir_movimiento` y sus argumentos, las cuotas sin número, los números que no cambian,
  las aclaraciones y que es todo o nada); la viñeta de la aclaración (`:354-362`) aclara que registrar
  olvida la aclaración pero recuerda el grupo. `docs/api/telegram.md`: fila «Corrige» junto a «Registra»
  (`:106`) con el `message`, los pendientes en el formato del registro y los botones del grupo (solo el
  `message` si no queda ninguno). `docs/api/contrato-api.md` (`:65`): «…registra gastos de tarjeta a N
  cuotas y corrige por número lo que acaba de registrar…». Se verifica leyendo los tres contra las
  deltas. Riesgo, ítem 3: el texto de la fila dice que el chat web lo muestra desde FIN-271.
- [x] 5.2 `bruno-personal/`: si tiene requests del asistente, uno de corregir como `corregir-categoria`
  (ruta, cuerpo, autenticación), sin ejecutarlo.
- [x] 5.3 `docs/verificaciones-manuales.md`: sección nueva «Corregir el grupo contra Gemini» tras «Las
  cuotas contra Gemini» (`:650-691`), con los escenarios de «Lo que recibe el modelo con un grupo
  recordado» (foto de un recibo con dos productos en la Mastercard y «el 1 en Salud y a 3 cuotas»; dos
  gastos en la Mastercard y «a 3 cuotas»), «el 2 por 5.000», «el 1 con fecha de ayer», una consulta en
  medio que no lo olvida, y uno en el bot que muestre la lista corregida con los botones. Cuándo correrla:
  al tocar `grupo-recordado.txt`, la regla 1 de `instrucciones.txt` o `corregir_movimiento` en
  `funciones.json`. La corre el `probador` con el paso 6 en verde.

## 7. Una foto no recibe el grupo; una corrección sin cambios es aclaración

Skills: `integracion-llm`.
Origen: la verificación contra Gemini (reenviar la foto de un recibo recordado daba 9 de 9
`UPDATE_TRANSACTIONS` sin cambios). Decisión del usuario del 07-11-2026; `design.md`, decisiones 3 y 4.

- [x] 7.1 Tests primero, fallando. `AssistantUseCaseTest`: con un grupo vigente y un mensaje con imágenes o
  con audio, el contexto que recibe el modelo va con `grupo` vacío (con solo texto, lo trae), y el grupo no
  se borra si la respuesta es una consulta; una `corregir_movimiento` con la categoría, la cuenta, el monto,
  la descripción, el día o las cuotas iguales a los del pendiente (cuotas `null` y 1 cuentan iguales) da
  `asistente.correccion.sin-cambios` sin llamar a `PendingCorrectionPort.correct`; con un campo igual y otro
  distinto, el puerto recibe solo el distinto; con dos llamadas y una sin cambios, el mensaje nombra solo
  el número de la otra. `GeminiAssistantAdapterTest`: sin grupo la petición no declara `corregir_movimiento`
  (sí `crear_movimiento` y las consultas); con grupo la declara.
- [x] 7.2 `AssistantUseCase`: el contexto va sin grupo si el mensaje trae imágenes o audio (`grupoVigente`
  no cambia y `recordar` sigue su tabla); al resolver una corrección, los campos iguales al pendiente se
  quitan, las llamadas vacías se quitan y sin ninguna es `sin-cambios`. `GrupoVigente` conserva lo que haga
  falta para comparar (nombres, monto, descripción, día, cuotas).
- [x] 7.3 `GeminiAssistantAdapter`: la lista de funciones de la petición omite `corregir_movimiento` cuando
  `contexto.grupo()` está vacío. `grupo-recordado.txt`: se quita la viñeta «una foto, un audio o un gasto
  descrito es siempre un movimiento nuevo…» y su cita en el test de las reglas del bloque.
- [x] 7.4 `docs/api/asistente.md`, viñeta «El grupo registrado se recuerda y se corrige por número»: un
  mensaje con imágenes o audio no recibe el grupo (siempre registra o consulta) y un dato igual al actual no
  cuenta como cambio. `docs/verificaciones-manuales.md`, sección «Corregir el grupo contra Gemini»: la fila
  del recibo repetido pasa a esperar `CREATE_TRANSACTION` por la regla del contexto, no por la viñeta.
- [x] 7.5 Verificar: `.\gradlew.bat test --tests "*AssistantUseCaseTest" --tests "*GeminiAssistantAdapterTest"
  --tests "*StubAssistantAdapterTest" --tests "*ArquitecturaTest"`. La re-verificación contra Gemini la
  corre el `probador` con el paso 6 en verde.

## 6. Verificación

- [x] 6.1 `.\gradlew.bat build` en verde, con los conteos de tests y la cobertura.
- [x] 6.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos de requests y aserciones.
