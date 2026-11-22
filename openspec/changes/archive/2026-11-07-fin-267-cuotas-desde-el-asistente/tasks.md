# Tasks

Mapa de esta implementación (paquete base `com.oscargabriel.financeapp`, tests en el mismo paquete
bajo `src/test/java`). Los números de línea son los de `dev` en 4d476e4.

- `core/domain/model/CreateTransactionCommand` (`:15-30`): componente nuevo `Integer
  plannedInstallmentCount`, al final. Sus constructores: `CreateTransactionRequest` (web, manda
  `null`), `PendienteDelAsistenteAdapter.comando`, y en tests `PendienteDelAsistenteAdapterTest` y
  `TransactionControllerTest`.
- `ia/domain/model`: `AssistantDecision.CrearMovimiento` gana `String cuotas` al final (los dos
  constructores cortos mandan `null`); `NewMovement` gana `Integer plannedInstallmentCount`;
  `CreatedMovement` gana `int number` al principio e `Integer plannedInstallmentCount` al final;
  `UserAccount` gana `boolean tarjeta`; `AssistantContext` gana `List<String> tarjetas` tras
  `cuentas`. Constructores en tests: `AsistenteMother`, `AssistantUseCaseTest`,
  `AssistantControllerTest`, `GeminiAssistantAdapterTest`, `StubAssistantAdapterTest`.
- `telegram/domain/model/RespuestaDelAsistente.Movimiento` (`:49-51`): gana `Integer numero` al
  principio e `Integer cuotas` al final. Constructores: `AsistenteDelBotAdapter` (`:77-90`), y en
  tests `TelegramMother`, `TextosDelBotTest`, `AsistenteDelBotAdapterTest`.
- Claves nuevas, en `messages.properties` y `messages_en.properties` junto a las de `:284-292` y
  `:328-332`: `asistente.frase.gasto-cuotas` (`un gasto de {0} en {1} ({2}) a {3,number,#} cuotas` /
  `an expense of {0} in {1} ({2}), paid in {3,number,#} installments`), `asistente.cuotas`
  (`Las cuotas tienen que ser un número entero de 1 a 48.` / `The number of installments must be a
  whole number from 1 to 48.`) y `telegram.rotulo.cuotas` (`Cuotas:` / `Installments:`). Los errores
  del alta reusan `error.cuotas.solo-tarjeta`, `error.cuotas.tarjeta-sin-dias`,
  `error.compra.monto-minimo`, `error.cuotas-planeadas.solo-gasto-pendiente` y
  `error.cuotas-planeadas.fecha-futura` (`messages.properties:48-51`, `:69`).

## 1. El alta en lote acepta las cuotas

Skills: ninguna (amplía un comando y aplica reglas que ya existen).

- [x] 1.1 Tests primero, fallando, en `CreateTransactionsUseCaseTest`: un gasto `PENDING` en una
  tarjeta con corte y pago con `plannedInstallmentCount` 3 se guarda con 3 (el `saveAll` lo recibe);
  con `null` se guarda `null` y no se consulta `UserRepositoryPort`; con 3 da `INVALID_INPUT` con
  field `[0].plannedInstallmentCount` y la clave de cada caso: cuenta `CASH`
  (`error.cuotas.solo-tarjeta`), tarjeta sin `statementDay` (`error.cuotas.tarjeta-sin-dias`), un
  `INCOME` o un lote `CONFIRMED` (`error.cuotas-planeadas.solo-gasto-pendiente`), fecha de mañana en
  la zona del perfil (`error.cuotas-planeadas.fecha-futura`) y 2 COP (`error.compra.monto-minimo`).
  Un lote con un error de cuotas en `[1]` y otro de cuenta en `[0]` trae los dos.
- [x] 1.2 `CreateTransactionCommand`: el componente nuevo, y `null` en
  `CreateTransactionRequest.toCommand` y en los tests que lo construyen.
  `CreateTransactionRequestTest` sigue verde: el request no gana campo.
- [x] 1.3 `CreateTransactionsUseCase` (`:43-118`): `UserRepositoryPort usuarios` en los campos; en
  `create`, la zona con `ZonaDelUsuario.de(usuarios, userId)` solo si algún elemento trae
  `plannedInstallmentCount` >= 2 (si no, `Mono.just` de la zona del `clock`, que nadie usa), pasada a
  `ValidacionDelLote` en el `Mono.zip`.
- [x] 1.4 `ValidacionDelLote` (`:55-67`, `aBorrador` `:91-128`): recibe la `ZoneId`; con 2 o más
  cuotas valida con `ReferenciasDelUsuario.claveSiNoAdmiteCuotas`, `PlanDeCompra.bajoElMinimo` y
  `unidadMinima` (moneda del monto recibido, del mapa `monedas`), estado `PENDING` y tipo `EXPENSE`, y
  la fecha contra `ahora` en esa zona, todo sobre `indice + ".plannedInstallmentCount"`; el
  `Transaction` (`:120-123`) lleva las cuotas en el último componente (`null` con 1 o sin cuotas).
  Si `PlanDeCompra.bajoElMinimo`/`unidadMinima` no son visibles desde aquí, se dejan package-private
  (mismo paquete).
- [x] 1.5 Verificar: `.\gradlew.bat test --tests "*CreateTransactionsUseCaseTest" --tests
  "*CreateTransactionRequestTest" --tests "*TransactionControllerTest"`.

## 2. El asistente interpreta, numera y responde las cuotas

Skills: `java-architect`, `bruno-cli`.

- [x] 2.1 Bruno primero, fallando, en `bruno/assistant/` tras `formatos-rango-invertido.yml` (seq 129),
  con el stub y `{{tokenAsistente}}`: `cuotas-recibo.yml` (seq 130: dos `crear_movimiento` de gasto
  en `Visa` con `cuotas` 3 y un tercero en `Efectivo` sin cuotas; 200, `number` 1, 2 y 3,
  `plannedInstallmentCount` 3, 3 y `null`, `message` contiene «a 3 cuotas»; guarda el `group.id` y el
  id del primero), `cuotas-pendientes.yml` (seq 131: `GET /api/transactions/pending` trae el primero
  con `plannedInstallmentCount` 3), `cuotas-una.yml` (seq 132: `cuotas` 1 → `null` y sin «cuotas» en
  `message`), `cuotas-fuera-de-rango.yml` (seq 133: `cuotas` 49 → `NEEDS_CLARIFICATION`, `group`
  `null`), `cuotas-sin-tarjeta.yml` (seq 134: `Efectivo` con `cuotas` 3 → `NEEDS_CLARIFICATION` con el
  texto de `error.cuotas.solo-tarjeta`), `cuotas-tarjeta-sin-dias.yml` (seq 135: tres gastos en
  `Tarjeta sin cupo` con `cuotas` 3 → el motivo de los días una sola vez en `message`),
  `cuotas-completar.yml` (seq 136: `completar {"cuenta":"Visa","cuenta_dicha":"Visa"}` tras la
  aclaración anterior → `CREATE_TRANSACTION` con `plannedInstallmentCount` 3) y
  `cuotas-confirmar.yml` (seq 137: `POST /api/transactions/groups/{id}/approve` del grupo de
  `cuotas-recibo` → 200 y el primero `CONFIRMED` con `installment` de la cuota 1 de 3). Antes de
  escribir el request de confirmar, `cuenta-efectivo.yml` confirma que `Efectivo` es `CASH`.
- [x] 2.2 Tests primero, fallando, en `AssistantUseCaseTest`: `cuotas` "3" en un gasto llega a
  `PendingMovementPort.register` con `plannedInstallmentCount` 3 y vuelve en `CreatedMovement`; "1" y
  ausente → `null`; "0", "49", "3.5" y "tres" → `NEEDS_CLARIFICATION` con `asistente.cuotas` sin
  registrar, y con varios movimientos prefijado por `asistente.aclaracion.movimiento-n`; `number` 1..n
  en orden con el «Otros» de un recibo ya insertado y con las cuotas del primer producto; `message`
  usa `asistente.frase.gasto-cuotas` solo en el gasto con cuotas; un `INVALID_INPUT` del alta con dos
  errores de la misma clave sale con el texto una vez (`descripciones`), y la aclaración se guarda
  con `cuotas` en la conversación; `contexto` lleva en `tarjetas` solo las cuentas con `tarjeta`.
- [x] 2.3 Modelo de `ia`: los componentes del mapa en `AssistantDecision.CrearMovimiento`,
  `NewMovement`, `CreatedMovement`, `UserAccount` y `AssistantContext`.
- [x] 2.4 `AssistantUseCase`: `cuotas(String)` junto a `monto` (`:326-342`), entero de 1 a 48 o
  `Aclaracion("asistente.cuotas")`, que devuelve `null` con 1 o vacío; `resolver` (`:227-238`) lo
  pasa a `Resuelto`, que gana `Integer cuotas`, y `Resuelto.nuevo`/`creado(RegisteredMovement, int
  number)`/`frase` (`:390-416`) lo usan (`frase` elige `asistente.frase.gasto-cuotas` con cuotas);
  `crear` (`:161-165`) numera con `i + 1`; `otros` (`:216-224`) copia `primero.cuotas()` (lo
  revierte el grupo 6);
  `descripciones` (`:380-384`) con `distinct()`; `DelUsuario.contexto` (`:449-452`) llena `tarjetas`.
- [x] 2.5 `FuncionesDelAsistente.movimiento` y `argumentos` (`:59-82`): el argumento `cuotas`.
  `funciones.json`: propiedad `cuotas` (`integer`, no requerida) en `crear_movimiento`: «Número de
  cuotas de un gasto en tarjeta de crédito, solo si el usuario lo dice («a 3 cuotas»). Si no dice a
  cuál movimiento aplica, va en todos sus gastos en tarjetas de crédito y en ninguno más.».
  `instrucciones.txt`: regla 14 con lo mismo, y debajo de las cuentas «Tarjetas de crédito del
  usuario:\n{tarjetas}». `GeminiAssistantAdapter` (`:155`): reemplaza `{tarjetas}` con `lista(...)`
  (o «ninguna» si está vacía, como haga `lista` con las cuentas). Tests en
  `GeminiAssistantAdapterTest` (las instrucciones llevan las tarjetas; la llamada con `cuotas` 3 da
  `CrearMovimiento` con "3") y `StubAssistantAdapterTest` (`completar` conserva `cuotas`).
- [x] 2.6 `AsistenteNombresR2dbcAdapter` (`:22-27`): `type = 'CREDIT' AS tarjeta` en la consulta de
  cuentas y su mapeo. Lo verifica Bruno (2.1, `cuotas-recibo` depende de que el contexto funcione) y
  la verificación manual del grupo 4.
- [x] 2.7 `PendienteDelAsistenteAdapter.comando`: pasa `movement.plannedInstallmentCount()`. Test en
  `PendienteDelAsistenteAdapterTest`.
- [x] 2.8 `AssistantMessageResponse.TransactionView` (`:32-48`): `number` primero y
  `plannedInstallmentCount` tras `occurredAt`, copiados de `CreatedMovement`. Test en
  `AssistantControllerTest`: el JSON trae los dos campos y ninguno más de la lista del requisito.
- [x] 2.9 Verificar: `.\gradlew.bat test --tests "*AssistantUseCaseTest" --tests
  "*GeminiAssistantAdapterTest" --tests "*StubAssistantAdapterTest" --tests
  "*PendienteDelAsistenteAdapterTest" --tests "*AssistantControllerTest"`, y los requests de 2.1 con
  `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos -Objetivo assistant`.

## 3. El bot numera con el número del asistente y muestra las cuotas

Skills: ninguna (copia dos campos y agrega una línea a un texto existente).

- [x] 3.1 Tests primero, fallando: `TextosDelBotTest` — dos movimientos con `numero` 1 y 2 salen con
  esos números; uno con `cuotas` 3 lleva «Cuotas: 3» después de la línea del monto y el otro no;
  en `en`, «Installments: 3». `AsistenteDelBotAdapterTest` — `number` y `plannedInstallmentCount` de
  `CreatedMovement` llegan a `Movimiento`; en la consulta de movimientos van en `null`.
- [x] 3.2 `RespuestaDelAsistente.Movimiento`, `AsistenteDelBotAdapter.movimiento` y `movimientos`
  (`:77-90`), `TextosDelBot.registro` (`:50-60`, deja de numerar con `i + 1`) y `bloque` (`:212-222`:
  `m.numero()` y la línea de cuotas si `cuotas` > 1). `TelegramMother` con los componentes nuevos.
- [x] 3.3 Verificar: `.\gradlew.bat test --tests "*TextosDelBotTest" --tests
  "*AsistenteDelBotAdapterTest"`.

## 4. Contrato, colección personal y verificación manual

Skills: `bruno-cli`.

- [x] 4.1 `docs/api/asistente.md`: el ejemplo de `group` (`:100-130`) con `number` y
  `plannedInstallmentCount`, la fila `CREATE_TRANSACTION` (`:136`) con los dos campos, el argumento
  `cuotas` y las aclaraciones de cuotas donde el archivo lista las de un alta.
  `docs/api/telegram.md` (`:106`): «cada uno con el número que le dio el asistente» y la línea
  «Cuotas: N» si tiene más de una. `docs/api/contrato-api.md` (`:65`): «registra gastos de tarjeta a
  N cuotas». Se verifica leyendo los tres contra las deltas de spec.
- [x] 4.2 `bruno-personal/`: si tiene requests del asistente, uno con `cuotas` como `cuotas-recibo`
  (ruta, cuerpo, autenticación), sin ejecutarlo.
- [x] 4.3 `docs/verificaciones-manuales.md`: sección nueva «Las cuotas contra Gemini», tras «El
  primer mensaje contra Gemini» (`:592`), con los dos escenarios de *Las tarjetas que conoce el
  modelo* (foto de un recibo con «con la Mastercard a 3 cuotas»; «almuerzo 20 mil en efectivo y
  zapatos 300 mil con la Mastercard, a 3 cuotas») y uno en el bot que muestre «Cuotas: 3». Cuándo
  correrla: al tocar la regla de cuotas de `instrucciones.txt`, `funciones.json` o `{tarjetas}`. La
  corre el `probador` con el paso 6 en verde.

## 5. Verificación

- [x] 5.1 `.\gradlew.bat build` en verde, con los conteos de tests y la cobertura.
- [x] 5.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
  los conteos de requests y aserciones.

## 6. El «Otros» del recibo queda sin cuotas

Decisión del usuario tras el `code-review`: ver `design.md`, sección 4. Skills: `bruno-cli`.

- [x] 6.1 Tests primero, fallando, en `AssistantUseCaseTest` (clase `Cuotas`): un recibo con dos
  productos en la tarjeta con `cuotas` "3" y `total_recibo` mayor que su suma registra el «Otros» con
  `plannedInstallmentCount` `null` (los productos con 3) y `message` no dice cuotas junto a él. El
  test que hoy espera las cuotas del primer producto en el «Otros» se reescribe así.
- [x] 6.2 Bruno, fallando: en `bruno/assistant/`, un request `cuotas-recibo-otros.yml` (seq 138, el
  siguiente libre) con dos productos en `Visa` con `cuotas` 3 y un `total_recibo` que deja un «Otros»
  de 2 COP → 200 `CREATE_TRANSACTION`, productos con 3 y el «Otros» con `null`.
- [x] 6.3 `AssistantUseCase.otros`: el «Otros» se arma sin cuotas.
- [x] 6.4 `docs/api/asistente.md` (`:345-346`): «el «Otros» que agrega el asistente queda sin
  cuotas». `docs/verificaciones-manuales.md`, sección «Las cuotas contra Gemini»: el resultado
  esperado del recibo (`:668`) y la fila de `recibo-parcial.png` (`:676`) dicen que el «Otros» queda
  sin cuotas; la fila lleva la nota de que se corrió antes del grupo 6.
- [x] 6.5 Verificar: `.\gradlew.bat build` y `verificar-bruno.ps1 -RecargarDatos` en verde.
