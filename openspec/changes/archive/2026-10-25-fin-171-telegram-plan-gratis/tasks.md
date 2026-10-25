# Tasks

Riesgo del issue: ítem 2 (permisos). Lo cubren las tareas 3.1, 3.3 y 3.4 (`AtenderUpdateUseCaseTest`)
y el grupo 2 (`bruno/telegram/*-gratis*`).

## 1. El plan del bot por el puente

Skills: `java-architect`.

- [x] 1.1 Crear `telegram/domain/port/out/PlanDelBotPort.java` con `Mono<Boolean> accesoTotal(UUID usuario)`
  (Javadoc: el plan lo decide `ResolvePlanPort` del core; aquí solo si hay acceso total) y
  `puente/PlanDelBotAdapter.java` (`@Component`, `@AllArgsConstructor`, `private final ResolvePlanPort planes`)
  que devuelve `planes.effective(usuario).map(plan -> plan == Plan.PAID)`. Verifica
  `puente/PlanDelBotAdapterTest` (nuevo, como `TelegramUnlinkAdapterTest`): `PAID` da `true`, `FREE` da `false`.
- [x] 1.2 Sumar a `ChatsVinculadosPort` `Mono<UsuarioDelBot> usuarioConElTelefono(String telefono)` (Javadoc:
  el mismo usuario que vincularía `vincular`, sin escribir; vacío si no lo hay) e implementarlo en
  `TelegramChatR2dbcAdapter` con la constante `USUARIO_CON_EL_TELEFONO` y `usuario(row)`, logueando el
  error solo con su tipo como los otros métodos. `vincular` no cambia. Sin test en la suite (los
  `*R2dbcAdapter` los verifica `bruno/`): lo cubre `bruno/telegram/webhook-contacto-propio.yml`, que
  sigue vinculando a Ana, y `webhook-gratis-contacto.yml` del grupo 2.

## 2. Bruno y datos de prueba

Skills: `bruno-cli`.

- [x] 2.1 `docs/database/test-data.sql`: `\set telegram_gratis '10000000-0000-7000-8000-000000000016'` y
  `\set billetera_gratis` con un id libre de `20000000-…`; `telegram-gratis@financeapp.local` en la lista
  del `DELETE FROM finance.users` inicial (no en la de cortesías: es gratis); en el bloque de
  Telegram, `+573009990007` en la lista de admitidos y el usuario Bea (`first_name` `Bea`, `phone`
  `+573009990007`, `telegram_chat_id` 777020, la misma contraseña, `COP`, `America/Bogota`), con las
  categorías por defecto y una cuenta Billetera CASH, como Ana. El comentario del bloque dice para qué
  está. Verifica `psql -U postgres -d financeapp -v ON_ERROR_STOP=1 -f docs/database/test-data.sql`.
- [x] 2.2 Requests nuevos en `bruno/telegram/`, `seq` desde 81, `update_id` 10401 y 10402, escritos
  antes de los grupos 3 y 4 y vistos fallar donde aplique (83 falla sin el grupo 3, 87 sin el 4):
  - `login-telegram-gratis.yml` (81): login de Bea, `bru.setVar("tokenTelegramGratis", …)`.
  - `webhook-gratis-registra.yml` (82): desde el chat 777020 el texto `crear_movimiento {…}` en Billetera,
    200.
  - `pendientes-gratis-sin-registro.yml` (83): `GET /transactions/pending` de Bea, longitud 0. Criterio 1.
  - `perfil-gratis-vinculado.yml` (84): `GET /users/me`, `telegramLinked` `true` y `plan` `FREE`. Criterio 2.
  - `desvincular-gratis.yml` (85): `DELETE /users/me/telegram`, 200, `telegramLinked` `false`, `phone`
    `+573009990007`, `plan` `FREE`. Criterio 4.
  - `webhook-gratis-contacto.yml` (86): contacto propio `573009990007` con `user_id` 777020 desde el chat
    777020, 200.
  - `perfil-gratis-sin-vincular.yml` (87): `GET /users/me`, `telegramLinked` `false`. Criterio 3.
  Cada uno con su `docs` corto (el texto del bot lo fija `AtenderUpdateUseCaseTest`). En `folder.yml`, un
  párrafo sobre `telegram-gratis@` y el `seq` 81-87, que también **pide los datos recién cargados**.
- [x] 2.3 `UserUseCaseTest.DesvincularTelegram`: un test con `planes.effective` en `FREE` que desvincula y
  devuelve el perfil con `FREE`, sin error. Criterio 4.

## 3. El bot calla con un usuario gratis

Sin skills de dominio.

En `AtenderUpdateUseCaseTest`: `@Mock private PlanDelBotPort planes;` y, en `escenario()`,
`lenient().when(planes.accesoTotal(any())).thenReturn(Mono.just(true))`, para que los tests existentes
sigan con acceso total. Un helper `gratis()` que lo pisa con `false` para `TelegramMother.ana().id()`.

- [x] 3.1 Tests nuevos en un `@Nested class UsuarioGratis` de `AtenderUpdateUseCaseTest`, uno por caso,
  con `vinculado()` y `gratis()`: texto (`verifyNoInteractions(asistente)`, `bot.enviar` nunca);
  foto con `TelegramMother.foto()` (`bot.descargar` nunca); `/start`, `/desvincular` y contacto
  compartido (`bot.enviar` nunca, `chats.vincular` y `chats.desvincular` nunca); el log sin teléfono
  ni texto; y, con `sinVincular()`, un texto recibe `SIN_VINCULAR` sin consultar `planes`. Criterio 1
  y riesgo ítem 2.
- [x] 3.2 `AtenderUpdateUseCase`: campo `private final PlanDelBotPort planes;` y un método privado
  `soloConAccesoTotal(UsuarioDelBot usuario, long chatId, Supplier<Mono<RespuestaDelBot>> respuesta)` que
  hace `planes.accesoTotal(usuario.id())` y, con `true`, `Mono.defer(respuesta)`; con `false`, loguea en
  `info` `Chat {} de un usuario sin acceso total: no se responde` (chat e id del usuario) y devuelve
  vacío. Lo usan `responder(MensajeDeTelegram)` alrededor de `vinculado(usuario, mensaje)` y
  `responder(BotonDeTelegram)` alrededor de `resolverBoton(usuario, boton)`, dentro del `map` que ya
  existe (no antes: un gratis no puede caer en `defaultIfEmpty`). Actualizar el Javadoc de la clase
  (FIN-171). Verifica la tarea 3.1.
- [x] 3.3 Botones de un gratis en `UsuarioGratis`: Confirmar, Descartar, Desvincular y Cancelar
  (`TelegramMother.pulsar(...)`) cierran la espera (`bot.cerrarEspera` una vez) y no llaman a `grupos`,
  `chats.desvincular`, `bot.quitarBotones`, `desvinculado` ni `bot.enviar`. Criterio 1.
- [x] 3.4 Vuelta a pago en `UsuarioGratis`: dos updates seguidos del mismo chat, `planes.accesoTotal`
  devuelve `false` y después `true`; el segundo `/start` recibe el saludo de chat vinculado y
  `chats.vincular` nunca se llama. Un fallo de `accesoTotal` en un texto responde `REINTENTAR` y en un
  botón `NO_GUARDADO`. Criterio 2.

## 4. Un usuario gratis no vincula el chat

Sin skills de dominio.

- [x] 4.1 Test en `Vinculacion` de `AtenderUpdateUseCaseTest`: con `sinVincular()`,
  `chats.usuarioConElTelefono(TelegramMother.TELEFONO)` devolviendo Ana y `gratis()`, un contacto propio
  recibe `SIN_ACCESO_TOTAL` («Telegram requiere acceso total.», `TecladoDelBot.QUITAR`) y
  `chats.vincular` nunca se llama. Otro: sin usuario para el teléfono, `NO_VINCULADO` sin consultar
  `planes`. Los tests existentes de vinculación exitosa suman el stub de `usuarioConElTelefono` con Ana.
  Criterio 3.
- [x] 4.2 `AtenderUpdateUseCase`: constante `SIN_ACCESO_TOTAL` y, en `sinVincular`, el teléfono E.164
  pasa por `chats.usuarioConElTelefono`, después por `planes.accesoTotal`; con `true` sigue
  `chats.vincular(chatId, telefono)` como hoy, con `false` sale `SIN_ACCESO_TOTAL` con un log `info`
  sin teléfono; vacío sigue cayendo en `NO_VINCULADO`. Verifica la tarea 4.1.
- [x] 4.3 `TelegramWebhookIT`: `@MockitoBean private PlanDelBotPort planes;` con `true` en `setUp`, y
  el test que vincula (`chats.vincular`, hoy línea 153) suma el stub de `chats.usuarioConElTelefono`.
  Sin el mock, `ResolvePlanUseCase` intentaría leer la base. Verifica el IT entero en verde.

## 5. Contrato y guía

Sin skills de dominio.

- [x] 5.1 `docs/api/telegram.md`: en *Vincular el chat*, que vincular exige acceso total; en la tabla de
  mensajes, una fila «Con el contacto propio y un teléfono que vincula, de un usuario gratis» →
  `Telegram requiere acceso total.`, quita el botón; y un párrafo **Plan gratis** (FIN-171): un chat
  vinculado a un usuario gratis no recibe respuesta a nada, el botón solo cierra la espera, el vínculo y
  `telegramLinked` se conservan y vuelve a responder con acceso total; desvincular sigue disponible con
  `DELETE /api/users/me/telegram`. Sin cambios en `contrato-api.md`: ninguna ruta cambia. En
  `docs/api/usuarios.md`, una línea en `DELETE /api/users/me/telegram`: no exige acceso total.
- [x] 5.2 `AGENTS.md`, párrafo de `ResolvePlanPort` (línea ~140): los consumidores suman el bot de
  Telegram, con `PlanDelBotPort` y `PlanDelBotAdapter` de `puente/` (FIN-171), y la frase futura queda
  solo para `ia`.

## 6. Verificación

- [x] 6.1 `.\gradlew.bat build` en verde con los conteos de tests y la cobertura (línea ≥ 85 %, rama ≥ 90 %).
- [x] 6.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde (incluye
  `bru run . -r --env local`, `check-saldos.sql` y `check-refresh-tokens.sql`), con los conteos reales.

