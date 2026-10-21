## 1. Desvincular desde el perfil (core)

Skills: `java-architect`, `bruno-cli`.

Paquete base `src/main/java/com/oscargabriel/financeapp/`; tests en el mismo paquete bajo `src/test/java`.

- [x] 1.1 Requests de Bruno del endpoint, escritos antes y fallando (404 hasta 1.6), al final de
  `bruno/telegram/` (Ana, `tokenTelegram`; tras el `seq` 50 tiene `phone` `+573009990003` y el chat
  777001 sin vincular), con `update_id` desde 10301 y los `seq` 53, 61 y 62 reservados para el grupo 2:
  - `webhook-contacto-tras-parche.yml` (`seq` 51, 10301): contacto propio de 777001 con
    `573009990003`, copia de `webhook-contacto-propio.yml`; `perfil-revinculado.yml` (52): `GET
    /users/me` con `telegramLinked` `true`.
  - `desvincular.yml` (54): `DELETE /users/me/telegram` → 200, `telegramLinked` `false`, `phone`
    `+573009990003`.
  - `desvincular-sin-chat.yml` (55): el mismo `DELETE` otra vez → 200, mismo perfil.
  - `desvincular-remove-phone-invalido.yml` (56): `?removePhone=si` → 400 `VALIDATION_ERROR` en
    `removePhone`.
  - `desvincular-sin-credenciales.yml` (57) → 401; `desvincular-con-basic.yml` (58), con
    `{{basicUsername}}`/`{{basicPassword}}` como `webhook-con-basic.yml` → 401.
  - `webhook-contacto-tras-desvincular.yml` (59, 10303) y `perfil-tras-revincular.yml` (60):
    `telegramLinked` `true`.
  - `desvincular-y-borrar-celular.yml` (63): `?removePhone=true` → 200, `phone` `null`,
    `telegramLinked` `false`.
  - `webhook-contacto-sin-celular.yml` (64, 10305) y `perfil-sin-celular.yml` (65): `telegramLinked`
    `false`.
  - `parche-vuelve-al-celular.yml` (66): `PATCH` con `+573009990003`;
    `webhook-contacto-tras-volver.yml` (67, 10306) y `perfil-tras-volver.yml` (68): `telegramLinked`
    `true`, lo que prueba que la lista de admitidos no cambió.
  Verifica: `bru run telegram -r --env local` con 404 en los `DELETE` antes de 1.6.
- [x] 1.2 Modelo `core/domain/model/SavedProfile.java`: `record SavedProfile(UserProfile profile, Long
  unlinkedChatId)`, nulo si no se desvinculó un chat vinculado (design, decisión 3).
- [x] 1.3 Puerto de salida `core/domain/port/out/TelegramUnlinkPort.java`: `Mono<Void> unlinked(UUID
  userId, long chatId)`. Javadoc: el chat ya se limpió; avisa y olvida en Telegram.
- [x] 1.4 `UserRepositoryPort`: `updateProfile` devuelve `Mono<SavedProfile>`; nuevo
  `Mono<SavedProfile> unlinkTelegram(UUID id, boolean removePhone)`, vacío si el usuario no está
  activo. `UserR2dbcAdapter`: `ACTUALIZAR_PERFIL` suma `unlinked_chat_id` con `old.` (design,
  decisión 3); constante nueva `DESVINCULAR_TELEGRAM`; `perfil(Row)` se mantiene y un
  `guardado(Row)` nuevo arma el `SavedProfile`. Sin test en la suite (`*R2dbcAdapter` excluido): lo
  verifican los requests de 1.1 y `bruno/users/`.
- [x] 1.5 `UserPort.unlinkTelegram(UUID userId, boolean removePhone)` → `Mono<UserProfile>`.
  `UserUseCase`: inyecta `TelegramUnlinkPort`; `unlinkTelegram` con `switchIfEmpty(usuarioNoActivo)`;
  `update` pasa a usar el `SavedProfile`; método privado `avisar(UUID, SavedProfile)` que llama al
  puerto solo con `unlinkedChatId` no nulo y traga su error con `onErrorResume` y un `log.warn` con el
  tipo (design, decisión 4). Verifica `UserUseCaseTest`: `desvincularAvisaConElChatQueSeLimpio`,
  `desvincularSinChatNoAvisa`, `desvincularConUsuarioInactivoEs401`,
  `unAvisoFallidoNoCambiaElPerfilDevuelto` (para `update` y `unlinkTelegram`),
  `cambiarElCelularAvisaConElChatAnterior`, `unParcheSinChatDesvinculadoNoAvisa`; los tests de
  `update` que ya existen se ajustan al `SavedProfile` del mock, sin cambiar lo que comprueban.
- [x] 1.6 `UserController`: `@DeleteMapping("/telegram")` con `@RequestParam(required = false) String
  removePhone`, parseado a mano dentro de `Mono.defer` (`true`/`false` sin distinguir mayúsculas,
  ausente = `false`, otro = `BadRequestException` 400 `VALIDATION_ERROR` en `removePhone`) → 
  `usuarios.unlinkTelegram(...)` → `UserProfileResponse::from`. Verifica `UserControllerTest`:
  `desvincularSinParametroNoBorraElCelular`, `desvincularConRemovePhoneTrueLoBorra` (también `TRUE`),
  `unRemovePhoneMalFormadoEsUn400EnSuCampo`; `UsersIT`: agrega `"DELETE /api/users/me/telegram"` a
  los `@ValueSource` de `sinCredencialesEsUn401ConElRetoDelJwt` y `conElBasicCompartidoEsUn401` (y el
  `DELETE` a `pedir` si no lo soporta). Los requests de 1.1 pasan.

## 2. Aviso y olvido (telegram, ia, puente)

Skills: `java-architect`, `bruno-cli`.

- [x] 2.1 Requests de Bruno del olvido, antes y fallando hasta 2.5: `webhook-aclaracion-antes-de-desvincular.yml`
  (`seq` 53, 10302): `crear_movimiento` sin cuenta con descripción `Olvidado al desvincular`, copia de
  `webhook-aclaracion-sin-cuenta.yml`; `webhook-respuesta-tras-olvido.yml` (61, 10304): `completar
  {"cuenta":"Billetera"}`; `pendientes-tras-olvido.yml` (62): `GET /transactions/pending` de Ana sin
  ningún movimiento `Olvidado al desvincular`. Verifica: `bru run telegram -r --env local`.
- [x] 2.2 `ia`: puerto de entrada `ia/domain/port/in/ForgetConversationPort.java` (`Mono<Void>
  forget(UUID userId, AssistantChannel canal)`) y `ia/application/usecase/ForgetConversationUseCase.java`
  (`@Service`, `@AllArgsConstructor`, delega en `ConversationPort.delete`). Verifica
  `ForgetConversationUseCaseTest.borraLaConversacionDeEseCanal`.
- [x] 2.3 `telegram`: `AsistenteDelBotPort` suma `Mono<Void> olvidarConversacion(UUID usuario)`;
  `puente/AsistenteDelBotAdapter` inyecta `ForgetConversationPort` y lo llama con
  `AssistantChannel.TELEGRAM`. Verifica `AsistenteDelBotAdapterTest.olvidaSoloLaConversacionDeTelegram`.
- [x] 2.4 `telegram`: puerto de entrada `telegram/domain/port/in/ChatDesvinculadoPort.java` (`Mono<Void>
  atender(UUID usuario, long chatId)`) y `telegram/application/usecase/ChatDesvinculadoUseCase.java`
  (`@Service`, `@Slf4j`, `@AllArgsConstructor`, con `AsistenteDelBotPort` y `BotDeTelegramPort`):
  olvida y después envía `DESVINCULADO` (texto de la spec `telegram`, `TecladoDelBot.NINGUNO`), cada
  paso con `onErrorResume` que loguea el tipo del error (design, decisiones 4 y 5). Verifica
  `ChatDesvinculadoUseCaseTest`: `olvidaLaConversacionYEnviaElAviso`,
  `unOlvidoFallidoNoImpideElAviso`, `unAvisoRechazadoTerminaSinError`.
- [x] 2.5 `puente/TelegramUnlinkAdapter.java` (`@Component`, `@AllArgsConstructor`): implementa
  `TelegramUnlinkPort` llamando a `ChatDesvinculadoPort.atender`. Verifica
  `TelegramUnlinkAdapterTest.pasaElUsuarioYElChatAlBot`. Los requests de 2.1 pasan.

## 3. Contrato y documentación

- [x] 3.1 `docs/api/usuarios.md`: sección `DELETE /api/users/me/telegram` (parámetro, respuestas 200,
  400 y 401, sin aviso si no había chat, la lista de admitidos no cambia), y en `PATCH /api/users/me`
  el aviso al chat. `docs/api/contrato-api.md`: fila nueva tras la de `PATCH /api/users/me`.
- [x] 3.2 `bruno/telegram/folder.yml`: párrafo de FIN-148 en `docs` (del `seq` 51 al 68, el aviso no
  se ve desde Bruno y lo fija `ChatDesvinculadoUseCaseTest`). `docs/database/test-data.sql`: el
  comentario de la sección de Telegram nombra la desvinculación desde el perfil.
- [x] 3.3 `AGENTS.md`, tabla *Módulos*: la fila de `puente/` suma que conecta el core con `telegram`
  (FIN-148), y el párrafo siguiente nombra `TelegramUnlinkPort` como ejemplo de ese sentido (design,
  decisión 2).
- [x] 3.4 `bruno-personal/`: request nuevo `DELETE /users/me/telegram` con Bearer, sin ejecutarlo.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura.
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con
  los conteos de requests y aserciones.
