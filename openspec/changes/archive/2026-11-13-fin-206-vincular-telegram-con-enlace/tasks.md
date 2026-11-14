# Tasks

Mapa de lo explorado al proponer. Rutas de Java relativas a `src/main/java/com/oscargabriel/financeapp/`
y sus tests a `src/test/java/com/oscargabriel/financeapp/`. Decisiones: `design.md` (D1 a D10).

## 1. Base de datos: la tabla del pedido y el índice parcial del celular

Skills: base-de-datos. Riesgo, ítem 1 (tabla nueva e índice).

- [x] 1.1 `docs/database/schema.sql`: tabla `finance.telegram_link_requests` (`user_id uuid` PK con FK
  a `finance.users` `ON DELETE CASCADE`, `token_hash varchar(64) NOT NULL UNIQUE`, `chat_id bigint
  NULL`, `expires_at timestamptz NOT NULL`), con un comentario que diga que el core escribe el pedido y
  el bot lo abre y lo consume (D1). `ux_users_phone` (línea ~219) pasa a `WHERE phone IS NOT NULL AND
  telegram_chat_id IS NOT NULL AND deleted_at IS NULL`, y su comentario deja de hablar del 409 (D7).
- [x] 1.2 `docs/database/update/20261113_01_enlace_de_telegram.sql`, con el formato de
  `20261107_01_grupo_del_asistente.sql`: crea la tabla, `DROP INDEX` + `CREATE UNIQUE INDEX` de
  `ux_users_phone` parcial, en una transacción. Encabezado: va **antes** del despliegue, no modifica
  filas ni reinicia los datos locales, rollback (`DROP TABLE` y el índice viejo, que falla si ya hay
  celulares repetidos). Se verifica aplicándolo a la base local y corriendo la comparación de esquemas
  de `docs/database/modelo-datos.md`.
- [x] 1.3 `docs/database/modelo-datos.md`: la tabla nueva y el índice del celular solo entre los chats
  guardados.

## 2. El SHA-256 compartido

- [x] 2.1 `compartido/domain/model/Sha256.java` (`static String hex(String)`, SHA-256 en hex
  minúsculas, como hoy `RefreshTokenGeneratorAdapter.hash`), con `Sha256Test` (un vector conocido y
  que dos llamadas den lo mismo). `core/infrastructure/adapter/out/security/RefreshTokenGeneratorAdapter.hash`
  delega en él (D2); `RefreshTokenGeneratorAdapterTest` sigue en verde sin cambios.

## 3. `POST /api/users/me/telegram/link`

Skills: java-architect, java-exceptions, bruno-cli. Riesgo, ítems 3 (endpoint nuevo que consume el
front) y 5 (`TELEGRAM_BOT_USERNAME`).

- [x] 3.1 Bruno primero, fallando: en `bruno/users/` (o junto a los de Telegram si la secuencia lo
  pide), `enlace-telegram.yml` (200, `url` empieza por `https://t.me/` y trae `?start=`, `expiresAt`
  presente; un script guarda el token en una variable), `enlace-telegram-gratis.yml` (Bea,
  `telegram-gratis@`: 403 `FULL_ACCESS_REQUIRED` en `plan`), `enlace-telegram-sin-celular.yml` (409
  `INVALID_STATE` en `phone`), `enlace-telegram-no-admitido.yml` (409 `INVALID_STATE` en `phone`),
  `enlace-telegram-sin-credenciales.yml` y `enlace-telegram-con-basic.yml` (401 `UNAUTHENTICATED` en
  `authorization`). Los usuarios sin `phone` y con `phone` sin admitir se toman de
  `docs/database/test-data.sql`; si no hay uno con acceso total, se siembra ahí.
- [x] 3.2 `core/domain/model/TelegramLink.java` (record `url`, `expiresAt` `Instant`).
  `core/domain/port/in/UserPort.java`: `Mono<TelegramLink> requestTelegramLink(UUID userId)`.
  Arrastra: `UserPort`, usado en 8 archivos (solo los que lo implementan o lo stubean).
- [x] 3.3 `core/domain/port/out/TelegramLinkRequestPort.java` (`Mono<Void> save(UUID userId, String
  tokenHash, Instant expiresAt)`) y `core/infrastructure/adapter/out/persistence/TelegramLinkRequestR2dbcAdapter.java`
  con el upsert de D4 (`ON CONFLICT (user_id) DO UPDATE SET token_hash, chat_id = NULL, expires_at`).
  `core/domain/port/out/RegistrationAllowlistPort.java`: `Mono<Boolean> isPhoneAllowed(String phone)`,
  y su consulta exacta en `RegistrationAllowlistR2dbcAdapter` (D3). Los dos adapters los verifica Bruno.
- [x] 3.4 `core/application/config/EnlaceDeTelegramProperties.java` (D10: `telegram.enlace`,
  `botUsername` con `@NotBlank` y `@Pattern("^[A-Za-z0-9_]{5,32}$")`, `vigencia` `Duration`).
  `src/main/resources/application.yaml`: `telegram.enlace.bot-username: ${TELEGRAM_BOT_USERNAME}` y
  `vigencia: ${TELEGRAM_ENLACE_VIGENCIA:10m}`; `src/test/resources/application.yaml` con un valor de
  prueba; `deployment/Dockerfile`, `-DTELEGRAM_BOT_USERNAME=entrenamiento_bot` en el `RUN` de
  entrenamiento (líneas ~77). `.claude/scripts/verificar-bruno.ps1` (junto a
  `$env:TELEGRAM_PROVEEDOR = 'stub'`, línea ~135) y `servidores.ps1` fijan
  `TELEGRAM_BOT_USERNAME` con un valor de prueba si la terminal no lo trae, para que la app levante
  sin tocar el `application-local.yaml`. `CloudRunConfigTest`: un test que pide
  `TELEGRAM_BOT_USERNAME` sin default en el `application.yaml` de `main`.
- [x] 3.5 `core/application/usecase/UserUseCase.requestTelegramLink`: `AccesoTotal.exigir` (403) →
  `usuarios.findActiveProfile` → sin `phone` o `isPhoneAllowed` falso, 409 `INVALID_STATE` en `phone`
  con la clave nueva `error.usuario.telegram-sin-celular-admitido` (en `messages.properties` y
  `messages_en.properties`) → token con `RefreshTokenGeneratorPort.generar()` dentro de
  `Mono.fromSupplier(...).subscribeOn(Schedulers.boundedElastic())` (D2) → `save` con su hash y
  `clock.instant().plus(vigencia)` → `TelegramLink("https://t.me/" + botUsername + "?start=" + token,
  expiresAt)`. `UserUseCase` recibe el generador, el puerto nuevo, el de la lista y las properties.
  `UserUseCaseTest`: el camino feliz (url y `expiresAt` con `RelojFijo`), gratis y sin celular da 403
  y no consulta el perfil, sin celular 409, no admitido 409, y en los rechazos `save` no se llama.
- [x] 3.6 `core/infrastructure/adapter/in/web/UserController`: `@PostMapping("/telegram/link")` →
  `usuarios.requestTelegramLink(UsuarioDelToken.de(jwt))`, mapeado a
  `adapter/in/web/dto/TelegramLinkResponse` (`url`, `expiresAt`). `UserControllerTest`: 200 con la
  forma, y el 403 y el 409 con su `code` y `field`. `UsersIT`: sin credencial y con el Basic, 401
  `UNAUTHENTICATED` en `authorization`. Los requests de 3.1 pasan.

## 4. El celular declarado deja de ser único

Skills: bruno-cli. Riesgo, ítem 3 (se quita el 409 del celular).

- [x] 4.1 Bruno primero, fallando: `bruno/auth/registro-celular-duplicado.yml` y
  `registro-celular-de-inactivo.yml` pasan a esperar 201 con ese `phone`;
  `bruno/users/modificar-perfil-celular-ajeno.yml` pasa a 200 con ese `phone`. Un request nuevo en
  `bruno/telegram/` para *Perfil con el celular de un usuario con el chat vinculado*: el parche toma
  el `phone` de un usuario vinculado y responde 200 con `telegramLinked` `false`, y el perfil del otro
  sigue con `telegramLinked` `true`. Los `docs:` de cada uno dicen FIN-206.
- [x] 4.2 `core/infrastructure/adapter/out/persistence/UserR2dbcAdapter.comoConflicto`: se borran la
  rama del celular, `INDICE_CELULAR` y su javadoc sobre FIN-147 (D7). Se borra la clave
  `error.usuario.celular-registrado` de `messages.properties` y `messages_en.properties`. Los
  comentarios de `test-data.sql` que dicen que el celular del inactivo «sigue ocupado» se corrigen.
  Los requests de 4.1 pasan con `-RecargarDatos`.

## 5. El bot: modelo, consultas y textos del enlace

Skills: java-architect. Riesgo, ítem 2 (vinculación de Telegram).

- [x] 5.1 `telegram/domain/model/MensajeDeTelegram.java`: `Optional<String> parametroDeStart()`, el
  texto después de `/start ` sin espacios al borde, vacío sin parámetro. `MensajeDeTelegramTest`:
  con token, sin parámetro, con espacios y un texto que no es `/start`.
- [x] 5.2 `telegram/domain/model/PedidoDeVinculacion.java` (record `UsuarioDelBot usuario`, `String
  phone`, `boolean admitido`) y `telegram/domain/model/Vinculacion.java` (record `UsuarioDelBot
  vinculado`, `List<Desvinculado> desvinculados`, con `Desvinculado(UUID usuario, long chatId, Locale
  idioma)`). `ChatsVinculadosPort`: se quitan `usuarioConElTelefono` y `vincular(long, String)`; se
  agregan `Mono<UsuarioDelBot> abrirEnlace(String token, long chatId, Instant ahora)`,
  `Mono<PedidoDeVinculacion> pedidoAbierto(long chatId, Instant ahora)` y `Mono<Vinculacion>
  vincular(UUID usuario, long chatId, String telefono, Instant ahora)`. Arrastra: `ChatsVinculadosPort`,
  usado en 5 archivos.
- [x] 5.3 `telegram/infrastructure/adapter/out/persistence/TelegramChatR2dbcAdapter`: las sentencias de
  D5 (`UPDATE … RETURNING` con el join a `users` activos), `pedidoAbierto` (pedido vigente del chat,
  usuario activo y no borrado, su `phone` y si está admitido) y `vincular` en una transacción (D6:
  `DELETE` del pedido, liberar con `RETURNING` de `old.telegram_chat_id`, el idioma y si el `phone` de
  antes estaba admitido, guardar). El token se hashea con `Sha256.hex`. Se borran
  `USUARIO_CON_EL_TELEFONO` y `liberarYGuardar`. Los errores se loguean solo con su tipo. Lo verifica
  Bruno (grupo 7).
- [x] 5.4 `telegram/application/usecase/TextosDelBot`: `enlaceAceptado()` (con `pedirContacto()`),
  `enlaceInvalido()` (con `QUITAR`), `numeroDistinto()` (con `pedirContacto()`); `sinVincular()` pasa a
  `QUITAR`. `messages.properties` y `messages_en.properties` (líneas ~329-345): claves nuevas
  `telegram.enlace-aceptado`, `telegram.enlace-invalido`, `telegram.numero-distinto`, y los textos
  nuevos de `telegram.sin-vincular`, `telegram.desvinculado` y `telegram.confirmar-desvincular`, con la
  tabla de *Los textos del bot en inglés* de la delta. `TextosDelBotTest`: cada texto nuevo o cambiado
  en los dos idiomas, con su teclado.

## 6. El bot: el flujo de vinculación

Skills: java-architect. Riesgo, ítem 2 (vinculación de Telegram).

- [x] 6.1 `telegram/application/usecase/AtenderUpdateUseCase.responder`, en el orden de D8, con el
  `Clock` inyectado: `/start <token>` → `chats.abrirEnlace` → enlace aceptado en el idioma del usuario
  del pedido, o enlace que no sirve en el de Telegram; contacto con `chats.pedidoAbierto` → contacto
  ajeno, número distinto (`telefonoE164` distinto del `phone` del pedido o inválido), sin admitir
  (`noVinculado`), gratis (`sinAccesoTotal`, con `planes.accesoTotal`), o `chats.vincular` → un
  `desvinculado.atender(usuario, chatId, idioma)` por cada desvinculado y después `recienVinculado`;
  `vincular` vacío se atiende como chat sin enlace. `sinVincular` consulta `pedidoAbierto`: con pedido,
  enlace aceptado otra vez; sin pedido, el texto nuevo. Se borra `vincular(long, String)` y la rama
  de `usuarioConElTelefono`; el javadoc de la clase dice FIN-206. `ChatDesvinculadoUseCase`: su
  javadoc nombra también la desvinculación por vincular el número en otra cuenta.
- [x] 6.2 `AtenderUpdateUseCaseTest` (con `TelegramMother` en `telegram/support/`): un test por
  escenario de la delta de `telegram`: enlace vigente en chat sin vincular y en chat vinculado a otra
  cuenta, el mismo enlace dos veces, enlace que no sirve (en inglés también), texto tras abrir el
  enlace, contacto propio sin enlace, contacto propio con teléfono admitido, contacto ajeno y sin
  `user_id` con enlace, otro número y sin E.164, no admitido, usuario gratis (y en inglés), vincular a
  un usuario en inglés desde un Telegram en español, otra cuenta desvinculada con su aviso antes del
  saludo, el aviso fallido no cambia el saludo, `vincular` vacío, `/start` sin parámetro en un chat
  vinculado sigue con el saludo y un chat vinculado gratis sigue sin respuesta salvo `/start <token>`.
  Los tests que hoy stubean `usuarioConElTelefono` o `vincular(long, String)` se reescriben con los
  métodos nuevos.
- [x] 6.3 `TelegramWebhookIT`: sus tres usos de la vinculación por contacto pasan a los métodos
  nuevos del puerto; el webhook sigue respondiendo 200.

## 7. Bruno: vincular con el enlace

Skills: bruno-cli. Riesgo, ítems 1 y 2.

- [x] 7.1 En `bruno/telegram/`, cada vinculación por contacto (`webhook-contacto-propio`,
  `webhook-contacto-tras-bot`, `webhook-contacto-tras-desvincular`, `webhook-contacto-tras-parche`,
  `webhook-contacto-tras-volver`, `webhook-gratis-contacto`) va precedida de un request que pide el
  enlace con el Bearer del usuario y guarda el token, y de otro que manda `/start {{token}}`; los
  `seq` siguientes se corren y `folder.yml` actualiza sus rangos. `webhook-gratis-contacto` pasa a pedir
  el enlace con acceso total y vencer la cortesía antes del contacto, o, si la colección no puede
  vencerla, a comprobar el 403 del enlace de Bea y que el perfil sigue sin vincular.
  `webhook-contacto-ajeno`, `webhook-contacto-en-grupo` y `webhook-contacto-sin-celular` se revisan
  contra la delta (sin enlace, el contacto no vincula). Requests nuevos: `/start` con un token que no
  existe, un contacto propio sin enlace (el perfil sigue `telegramLinked` `false`), un token reusado,
  un pedido reemplazado (pedir dos veces, abrir el primer token y compartir el contacto: el perfil
  sigue `false`; con el segundo, `true`) y la vinculación con el `phone` de otro usuario vinculado (el
  perfil del otro pasa a `false`).
- [x] 7.2 Un chat, un pedido abierto (D5, escenario *El chat abre los enlaces de dos cuentas*):
  request en `bruno/telegram/` que pide el enlace de dos usuarios con acceso total y celular admitido
  (el segundo pedido vence más tarde), abre desde un chat el del segundo y después el del primero, y
  comparte el contacto del primero: el perfil del primero pasa a `telegramLinked` `true`; un contacto
  del segundo desde ese chat ya no lo vincula. Falla con el `ORDER BY expires_at DESC LIMIT 1` de hoy.
  Después, `TelegramChatR2dbcAdapter.abrirEnlace`: con una fila abierta, en la misma transacción,
  `UPDATE … SET chat_id = NULL WHERE chat_id = :chat AND token_hash <> :hash`; `PEDIDO_ABIERTO` ya no
  necesita desempatar.
- [x] 7.3 Replicar en `bruno-personal/` (ignorada por git, sin ejecutarla) el request de pedir el
  enlace y los cambios de ruta, cuerpo y autenticación de 3.1, 4.1 y 7.1.

## 8. Contrato y documentación

- [x] 8.1 `docs/api/usuarios.md`: sección nueva `POST /api/users/me/telegram/link` (Bearer, sin cuerpo,
  200 con `url` y `expiresAt`, 403 `FULL_ACCESS_REQUIRED` en `plan` antes que 409 `INVALID_STATE` en
  `phone`, un pedido nuevo invalida el anterior); `PATCH /api/users/me` sin el 409 del celular.
  `docs/api/auth.md`: el alta sin el 409 del celular. `docs/api/contrato-api.md`: la fila del endpoint
  nuevo. `docs/api/generalidades.md:166`: se quita «o un celular de otro usuario (`field`: `phone`)».
- [x] 8.2 `docs/api/telegram.md`: la vinculación con `/start <token>` y el contacto de la cuenta del
  enlace, el contacto sin enlace, la desvinculación de otra cuenta con el mismo número, y la tabla de
  textos en inglés.
- [x] 8.3 `docs/arquitectura.md` (*Configuración local*, línea ~295): `telegram.enlace.bot-username`
  sin default. `docs/despliegue.md`: `TELEGRAM_BOT_USERNAME` en las variables del servicio (junto a la
  línea ~550) y el orden del update antes del despliegue. `docs/verificaciones-manuales.md` (paso 4,
  línea ~1073): vincular pidiendo el enlace desde el perfil y abriéndolo en el celular.

## 9. Verificación

- [x] 9.1 `gradlew build` en verde, con los conteos de tests y la cobertura (línea ≥ 85 %, rama
  ≥ 90 %).
- [x] 9.2 `verificar-bruno.ps1 -RecargarDatos` (`bru run . -r --env local`) en verde, con los conteos.

## Workflow follow-up

- Archivar el change en la rama `feature/fin-206-vincular-telegram-con-enlace` antes del PR.
- En Neon: snapshot, `20261113_01_enlace_de_telegram.sql` y `TELEGRAM_BOT_USERNAME` en Cloud Run
  antes de desplegar; `application-prod.yaml` local con la clave nueva.
- FIN-207 (front) consume el endpoint.
