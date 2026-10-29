Rutas de Java bajo `src/main/java/com/oscargabriel/financeapp/` y sus tests bajo
`src/test/java/com/oscargabriel/financeapp/`. Los textos se prueban con
`compartido/support/TextosReales.puerto()`, comparando el texto completo en los dos idiomas.

## 1. El idioma en el modelo del bot y en el update

Skills: `java-architect`.

- [x] 1.1 `telegram/domain/model/EventoDeTelegram.java`: declarar `String codigoDeIdioma()` y
  `default Locale idiomaDeTelegram()` (`en` si el código empieza por `en` sin distinguir mayúsculas;
  `es` con otro valor o nulo; design.md, decisión 3). `MensajeDeTelegram` y `BotonDeTelegram` ganan el
  componente `String codigoDeIdioma` al final. Test: `telegram/domain/model/MensajeDeTelegramTest`
  (`en-US`, `EN`, `en`, `pt-BR`, `""`, nulo) y uno de `BotonDeTelegram` en el mismo test.
- [x] 1.2 `telegram/infrastructure/adapter/in/web/dto/TelegramUpdateRequest.java`: `From` gana
  `@JsonProperty("language_code") String languageCode`; `CallbackQuery` gana `From from`; `mensaje(...)`
  y `boton(...)` pasan el código (nulo sin `from`). Sin validación. Test:
  `TelegramUpdateRequestTest` (mensaje y botón con y sin `language_code`) y en
  `TelegramWebhookIT` un update de texto y uno de botón con `from.language_code` `en` que responden 200
  (escenarios de *El update admite el idioma de Telegram*).
- [x] 1.3 `telegram/domain/model/UsuarioDelBot.java`: componente `Locale idioma` al final.
  `telegram/infrastructure/adapter/out/persistence/TelegramChatR2dbcAdapter.java`: `USUARIO_DEL_CHAT` y
  `USUARIO_CON_EL_TELEFONO` leen `u.language`, y `usuario(Row)` arma `Locale.of(language)`. Sin test en la
  suite (los `*R2dbcAdapter` los cubre `bruno/telegram/` y la corrida manual del grupo 4).
- [x] 1.4 `telegram/domain/model/TecladoDelBot.java`: `PedirContacto(String compartir)`,
  `ConfirmarDesvinculacion(String desvincular, String cancelar)` (conserva las constantes
  `DESVINCULAR`/`CANCELAR` de los datos) y `ConfirmarODescartar(UUID grupo, String confirmar, String
  descartar)`; se quitan las constantes `PEDIR_CONTACTO` y `CONFIRMAR_DESVINCULACION` (design.md,
  decisión 6). `telegram/infrastructure/adapter/out/telegram/TelegramBotApiAdapter.java`: `cuerpo(...)`
  dibuja los textos del teclado en vez de los literales; `PEDIR_CONTACTO` deja de ser constante del
  adapter. Test: `TelegramBotApiAdapterTest` (el `reply_markup` lleva los textos recibidos) y
  `StubTelegramBotAdapterTest`. Ajustar `telegram/support/TelegramMother.java` a las firmas nuevas
  (`UsuarioDelBot` con idioma, eventos con código).

## 2. Los textos del bot por idioma

Skills: ninguna de la tabla.

- [x] 2.1 `src/main/resources/messages.properties` y `messages_en.properties`: una clave `telegram.…`
  por cada texto de la tabla de *Los textos del bot en inglés* de la delta, con los españoles copiados
  tal cual de `AtenderUpdateUseCase`, `ChatDesvinculadoUseCase`, `TextosDelBot` y
  `TelegramBotApiAdapter` (tildes incluidas), los botones bajo `telegram.boton.…` y los plurales como
  `.uno` / `.varios` con `{0,number,#}`. Ingleses sin contracciones. Test:
  `compartido/infrastructure/adapter/out/TextosDeErrorTest` sigue en verde (cada clave en los dos
  archivos, sin vacías, con los mismos `{n}` y ninguna clave usada en el código sin texto).
- [x] 2.2 `telegram/application/usecase/TextosDelBot.java`: deja de ser estática;
  `TextosDelBot(TextoDeErrorPort textos, Locale idioma)` con `registro`, `saldo`, `movimientos` y
  `confirmados` resueltos por clave, `dinero` con `Locale.US` para `en` y `es-CO` para el resto, `tipo`
  y los rótulos por clave, y métodos para cada respuesta fija (`soloPrivados()`, `sinVincular()`,
  `contactoAjeno()`, `noVinculado()`, `sinAccesoTotal()`, `reintentar()`, `noAdmitido()`,
  `archivoNoAdmitido()`, `yaNoPendiente()`, `noGuardado()`, `descartados()`, `confirmarDesvincular()`,
  `sigueVinculado()`, `desvinculado()`, `yaVinculado(nombre)`, `recienVinculado(nombre)`) que devuelven
  `RespuestaDelBot` con su teclado y los textos de sus botones. `MAX_CARACTERES` y `MAX_MOVIMIENTOS`
  siguen estáticos; el recorte de `recortado` no cambia. Test: `TextosDelBotTest` pasa a instancia y
  gana los casos en inglés de los escenarios *Registro de un usuario en inglés*, *Saldo en inglés* y
  *Movimientos recortados en inglés*, más el monto `45.000,5 COP` / `45,000.5 COP`; los casos actuales
  en español siguen iguales (incluido el recorte a 4096).
- [x] 2.3 `telegram/application/usecase/AtenderUpdateUseCase.java`: gana `TextoDeErrorPort textos`; se
  quitan las constantes `RespuestaDelBot` y `yaVinculado`/`recienVinculado`. Con usuario, `new
  TextosDelBot(textos, usuario.idioma())`; sin él, con `evento.idiomaDeTelegram()` (`responder` de
  mensaje y botón, `sinVincular`, `SOLO_PRIVADOS`). `vincular` usa el idioma del `UsuarioDelBot` que
  devuelve `chats.vincular`, y `sinAccesoTotal` el del candidato. `vinculado(...)` captura su propio
  fallo con `reintentar()` en el idioma del usuario; el `onErrorResume` de `atenderMensaje` y
  `atenderBoton` usa el idioma de Telegram (design.md, decisión 4). `respuesta(RespuestaDelAsistente,
  ...)` recibe la instancia de `TextosDelBot`. `desvincular(...)` pasa `usuario.idioma()` a
  `desvinculado.atender`. Test: `AtenderUpdateUseCaseTest` con `TextosReales.puerto()` en vez de mock:
  los escenarios de *Los textos fijos del bot salen en el idioma del usuario vinculado* (salvo el
  cambio desde el perfil, que es la corrida manual) y de *Un chat sin vincular responde en el idioma
  de Telegram*, y los actuales en español siguen pasando contra los textos resueltos.

## 3. El aviso de desvinculación en el idioma del usuario

Skills: `java-architect`.

- [x] 3.1 `telegram/domain/port/in/ChatDesvinculadoPort.java`: `atender(UUID usuario, long chatId,
  Locale idioma)`. `telegram/application/usecase/ChatDesvinculadoUseCase.java`: gana `TextoDeErrorPort
  textos`, quita `DESVINCULADO` y envía `new TextosDelBot(textos, idioma).desvinculado()`. Test:
  `ChatDesvinculadoUseCaseTest` (aviso en español y en inglés, el fallo sigue sin propagarse).
- [x] 3.2 `core/domain/port/out/TelegramUnlinkPort.java`: `unlinked(UUID userId, long chatId, Language
  language)`. `core/application/usecase/UserUseCase.java`, `avisar(...)`: pasa
  `guardado.profile().language()`. `puente/TelegramUnlinkAdapter.java`: `Locale.of(language.code())`.
  Test: `UserUseCaseTest` (el `unlinked` recibe el idioma del perfil guardado, también cuando el mismo
  `PATCH` cambia `phone` y `language`: escenario *Cambio de celular e idioma en el mismo PATCH*) y
  `puente/TelegramUnlinkAdapterTest` (`EN` llega como `Locale` `en`).

## 4. Contrato y verificación manual

Skills: ninguna de la tabla.

- [x] 4.1 `docs/api/telegram.md`: filas `message.from.language_code` y `callback_query.from.language_code`
  en la tabla de campos (opcionales, sin validar), un párrafo *Idioma de las respuestas* con la regla
  (usuario vinculado: su idioma; sin vincular o no privado: `language_code`; al vincular: el del usuario
  del teléfono; montos `es-CO`/`en-US`, fechas `dd/mm/aaaa`), y la nota de que las tablas muestran los
  textos en español y los ingleses están en la spec `telegram`. Sin cambios en
  `docs/api/contrato-api.md` (mismo endpoint). Verificación: lectura.
- [x] 4.2 `docs/verificaciones-manuales.md`: sección nueva *El bot en inglés con los stubs*, que se
  corre al tocar `TextosDelBot`, `AtenderUpdateUseCase`, `ChatDesvinculadoUseCase` o las consultas de
  `TelegramChatR2dbcAdapter`. Pasos:
  guardar `phone`, `language`, `plan`, `plan_ends_at` y `telegram_chat_id` de `dev@financeapp.local`;
  ponerle `phone` `+573009990077` (agregado a `finance.registration_allowlist`), `plan` `COURTESY` y
  `language` `en`; levantar con `servidores.ps1 -Levantar TELEGRAM_PROVEEDOR=stub ASISTENTE_PROVEEDOR=stub`
  y mandar al webhook del 8081, con el secreto de la app y `update_id` altos (990100001…): el contacto
  propio desde el chat 990077 con `language_code` `es` (espera «Hi, <nombre>. This chat is now linked…»),
  un texto de registro (espera «I registered…» y el teclado con Confirm/Discard), `/desvincular`
  (Unlink/Cancel), `language` `es` por SQL y `/start` (saludo en español: el cambio vale desde el
  mensaje siguiente), `language` `en` y el botón `desvincular:confirmar` (aviso en inglés), y un texto
  desde el chat 990078 sin vincular con `language_code` `en-US` (texto y botón «Share my number»). Cada
  esperado se busca en `build/servidores/back.log` (`Bot stub: al chat …`). Al terminar, restaurar los
  valores guardados de `dev@`, quitar el número de la lista, descartar en la web lo pendiente y
  `servidores.ps1 -Detener`.

## 5. Verificación

- [x] 5.1 `.\gradlew.bat build` en verde, con los conteos de tests y la cobertura (85 % línea, 90 %
  rama).
- [x] 5.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos (equivale a `bru run . -r --env local` con `test-data.sql` recién cargado).
- [x] 5.3 La corrida de 4.2 con el `probador`, cada paso con su ok.
