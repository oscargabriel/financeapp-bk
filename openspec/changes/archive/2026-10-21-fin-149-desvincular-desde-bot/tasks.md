# Tasks

## 1. `/desvincular` con confirmación

Skills: `java-architect` (método nuevo en `ChatsVinculadosPort`, teclado nuevo, `AtenderUpdateUseCase`
consume `ChatDesvinculadoPort`), `bruno-cli`.

Rutas bajo `src/main/java/com/oscargabriel/financeapp/telegram/` y su espejo en `src/test/java`.

- [x] 1.1 Bruno primero, del `seq` 69 al 80 en `bruno/telegram/`, con el chat 777001 de Ana (vinculado
  desde el `seq` 67) y `update_id` desde 10307. Copiar la forma de `webhook-aclaracion-antes-de-desvincular.yml`
  (mensaje), `webhook-descartar.yml` (botón), `perfil-tras-volver.yml` (perfil) y
  `pendientes-tras-olvido.yml` (pendientes):
  - 69 `webhook-aclaracion-antes-del-comando.yml`: `crear_movimiento` sin cuenta, descripción
    «Olvidado al desvincular desde el bot».
  - 70 `webhook-comando-desvincular.yml`: texto `/desvincular`. 71 `perfil-tras-comando.yml`:
    `telegramLinked` `true` (el comando solo pregunta).
  - 72 `webhook-cancelar-desvincular.yml`: `data` `desvincular:cancelar`. 73 `perfil-tras-cancelar.yml`:
    `telegramLinked` `true`.
  - 74 `webhook-confirmar-desvincular.yml`: `data` `desvincular:confirmar`. 75
    `perfil-tras-desvincular-desde-bot.yml`: `telegramLinked` `false` y `phone` `+573009990003`.
  - 76 `webhook-comando-sin-vincular.yml`: `/desvincular` con el chat ya sin vincular, 200.
  - 77 `webhook-contacto-tras-bot.yml`: contacto propio `573009990003`. 78
    `perfil-revinculado-tras-bot.yml`: `telegramLinked` `true`.
  - 79 `webhook-respuesta-tras-olvido-del-bot.yml`: `completar {"cuenta":"Billetera"}`. 80
    `pendientes-tras-olvido-del-bot.yml`: ningún pendiente «Olvidado al desvincular desde el bot».
  - Agregar a `folder.yml` el párrafo *Desvincular desde el bot (FIN-149)*, del `seq` 69 al 80, con lo
    que no ve Bruno (los textos y los botones los fija `AtenderUpdateUseCaseTest`).
  Antes de implementar, `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`
  (colección entera: `telegram/` necesita el `accessToken` de `auth/login`) falla solo en 75
  (`telegramLinked` sigue `true`). El 80 pasa todavía, porque hoy `/desvincular` llega al asistente y
  un mensaje que no responde la aclaración ya la olvida; tras implementar, el comando no llega al
  asistente y el 80 es el que prueba que el botón Desvincular olvida la conversación. No se replica en `bruno-personal/`: no cambia ningún endpoint que esa colección
  llame, y estos requests simulan a Telegram contra el stub.
- [x] 1.2 `domain/model/MensajeDeTelegram.java`: `esDesvincular()`, con la misma regla que `esStart`
  (`/desvincular` exacto o seguido de un espacio, tras `strip`); extraer el chequeo a un privado
  `esComando(String)` que usen los dos. Test: `MensajeDeTelegramTest`, `esDesvincularConOSinParametro`
  (`/desvincular`, ` /desvincular `, `/desvincular ya`) y `noEsDesvincularOtroTexto` (`/desvincularme`,
  `desvincular`, `/start`, `null`).
- [x] 1.3 `domain/model/TecladoDelBot.java`: constante `CONFIRMAR_DESVINCULACION` y record
  `ConfirmarDesvinculacion()` con `DESVINCULAR = "desvincular:confirmar"` y `CANCELAR =
  "desvincular:cancelar"`. `infrastructure/adapter/out/telegram/TelegramBotApiAdapter.java`, método
  `cuerpo`: el `case` nuevo manda `inline_keyboard` con «Desvincular» y «Cancelar» y esos datos. Test:
  `TelegramBotApiAdapterTest.confirmarDesvinculacionMandaDosBotonesInline`, como
  `confirmarODescartarMandaDosBotonesInlineConElGrupo`. `StubTelegramBotAdapter` ya loguea el teclado
  con su `toString`: no cambia.
- [x] 1.4 `domain/port/out/ChatsVinculadosPort.java`: `Mono<Void> desvincular(UUID usuario, long
  chatId)`, con javadoc (no toca `phone` ni la lista de admitidos). `TelegramChatR2dbcAdapter`:
  constante `DESVINCULAR_CHAT` (`UPDATE finance.users SET telegram_chat_id = NULL WHERE id = :id AND
  telegram_chat_id = :chatId`), método `desvincular` con `doOnError` que loguea solo el tipo, como
  `usuarioDelChat`. Sin test en Gradle (`*R2dbcAdapter` está fuera de la suite): lo verifican 75 y 78
  de 1.1.
- [x] 1.5 `application/usecase/AtenderUpdateUseCase.java`:
  - Campo nuevo `private final ChatDesvinculadoPort desvinculado;` (lo inyecta `@AllArgsConstructor`).
  - Constantes `CONFIRMAR_DESVINCULAR` (texto de la spec, teclado `CONFIRMAR_DESVINCULACION`) y
    `SIGUE_VINCULADO` («Listo, este chat sigue vinculado a tu cuenta de FinanceApp.», `NINGUNO`).
  - `vinculado`: tras el `if` de contacto/`/start`, `if (mensaje.esDesvincular()) return
    Mono.just(CONFIRMAR_DESVINCULAR);`. En un chat sin vincular no cambia nada: `sinVincular` ya
    responde `SIN_VINCULAR`.
  - `responder(BotonDeTelegram)`: `.map(usuario -> resolverBoton(usuario, boton))`; `resolverBoton`
    despacha `DESVINCULAR` a `desvincular`, `CANCELAR` a `quitarBotones(boton).thenReturn(SIGUE_VINCULADO)`
    y el resto a `resolverGrupo` sin cambios.
  - `desvincular(UsuarioDelBot, BotonDeTelegram)`: `chats.desvincular(usuario.id(), boton.chatId())`,
    luego `quitarBotones(boton)`, luego `desvinculado.atender(usuario.id(), boton.chatId())`, y termina
    vacío (el aviso ya lo envió el puerto). Un error de `chats.desvincular` → log con el tipo y
    `REINTENTAR`, sin quitar botones ni avisar (design.md, decisión 4). `log.info` del chat
    desvinculado con el id del usuario, como el de vincular.
  - Actualizar el javadoc de la clase (FIN-149).
  Test: `AtenderUpdateUseCaseTest`, `@Mock ChatDesvinculadoPort desvinculado` y un `@Nested class
  Desvincular` con: `elComandoEnUnChatVinculadoPideConfirmarConLosBotonesSinLlegarAlAsistente`
  (parametrizado con `/desvincular` y `/desvincular ya`), `elComandoEnUnChatSinVincularRecibeElTextoFijo`,
  `desvincularQuitaElChatLosBotonesYDelegaElAviso` (verifica orden con `inOrder` y que `bot.enviar`
  no se llama desde el caso de uso), `unFalloAlDesvincularPideReintentarYDejaLosBotones`,
  `cancelarQuitaLosBotonesYNoCambiaNada`, `desvincularDeUnChatSinVincularRecibeElTextoFijo`.
  Cubren los criterios 1 a 5 del issue.
- [x] 1.6 `application/usecase/ChatDesvinculadoUseCase.java` y `domain/port/in/ChatDesvinculadoPort.java`:
  el javadoc dice que lo usan la cuenta (FIN-148) y el botón Desvincular del bot (FIN-149). Sin
  cambio de comportamiento.
- [x] 1.7 `docs/api/telegram.md`: en la tabla de mensajes, la fila de `/desvincular` en un chat
  vinculado (texto y botones) y la mención en la de chat sin vincular; `callback_query.data` admite
  `desvincular:confirmar` y `desvincular:cancelar`; párrafo **Desvincular desde el bot** con la tabla de
  los dos botones (respuesta y botones del mensaje), el aviso de FIN-148 y el olvido de la conversación.
  Sin fila nueva en `contrato-api.md`: el endpoint es el mismo.

## 2. Verificación

- [x] 2.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura (85 % línea, 90 % rama).
- [x] 2.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos reales de requests y asserts, sin omitidos ni cuentas descuadradas.

## Workflow follow-up

- Archivar el change en la misma rama, PR a `dev` y FIN-149 a `Por revisar` (`entregar.md`).
