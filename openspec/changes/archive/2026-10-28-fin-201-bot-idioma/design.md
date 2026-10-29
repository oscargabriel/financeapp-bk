## Context

Los textos fijos del bot viven en tres sitios de `telegram/application/usecase/`: las constantes
`RespuestaDelBot` de `AtenderUpdateUseCase` (y `yaVinculado`/`recienVinculado`), la constante
`DESVINCULADO` de `ChatDesvinculadoUseCase` y `TextosDelBot`, que arma el registro, el saldo y los
movimientos con `es-CO`. Los textos de los botones los escribe `TelegramBotApiAdapter` al dibujar
cada `TecladoDelBot`.

FIN-200 dejó el patrón para los textos por idioma: claves en `messages.properties` y
`messages_en.properties`, resueltas con `TextoDeErrorPort` (de `compartido/`) y un `Locale`.
`UsuarioDelBot` sale de `TelegramChatR2dbcAdapter`, que ya lee `finance.users` en cada update.

El texto que envía el bot no se ve por HTTP: el webhook siempre responde 200 y el stub de Telegram
solo deja el envío en el log.

## Goals / Non-Goals

**Goals:** todo texto que el bot envía, en el idioma que fija el epic; los españoles sin cambios.

**Non-Goals:** las fechas por idioma, traducir datos del usuario, los textos que ya arma el
asistente, la descripción y los comandos que Telegram muestra del bot.

## Decisions

### 1. El idioma del usuario vinculado sale de la misma consulta que lo identifica

`UsuarioDelBot` gana `Locale idioma`, y las dos consultas de `TelegramChatR2dbcAdapter`
(`USUARIO_DEL_CHAT` y `USUARIO_CON_EL_TELEFONO`, que también usa `vincular`) leen `u.language`. Se
lee en cada update, así que un cambio en el perfil vale desde el mensaje siguiente, sin otra ida y
vuelta a la base.

Descartado: **un puerto propio de idioma, como `LanguageQueryPort` de `ia`**. Sería una segunda
consulta por update sobre la misma fila que ya se lee.

### 2. El aviso de desvinculación recibe el idioma de quien lo pide

`ChatDesvinculadoPort.atender(UUID usuario, long chatId, Locale idioma)`. El bot le pasa el idioma del
`UsuarioDelBot`. El core se lo pasa por `TelegramUnlinkPort.unlinked(UUID userId, long chatId,
Language language)`, con el `language` del `UserProfile` guardado que ya tiene `UserUseCase.avisar`, y
`puente/TelegramUnlinkAdapter` lo traduce a `Locale.of(language.code())`.

Descartado: **que `ChatDesvinculadoUseCase` lea el idioma por el `userId`**. El aviso se envía antes de
que termine la operación del core que desvinculó: si un mismo `PATCH /api/users/me` cambia el `phone`
y el `language`, una lectura aparte podría ver el idioma anterior. El perfil guardado ya trae el
nuevo, y no hace falta otra consulta.

### 3. El idioma de un chat sin vincular lo da el evento

`MensajeDeTelegram` y `BotonDeTelegram` ganan `String codigoDeIdioma` (nulo si no llega), y
`EventoDeTelegram` declara `codigoDeIdioma()` y un `default Locale idiomaDeTelegram()` con la regla del
epic: `en` si el código empieza por `en`, sin distinguir mayúsculas; `es` con cualquier otro valor o
nulo. `TelegramUpdateRequest` lo toma de `message.from.language_code` y de un `from` nuevo en
`CallbackQuery`, sin validarlo.

Se usa en todo lo que se responde antes de conocer al usuario: chat sin vincular, contacto ajeno,
vinculación rechazada, chats no privados y el reintentar de un fallo previo. Una vez que el teléfono
identifica a un usuario (recién vinculado o gratis), manda el idioma de ese usuario.

### 4. Los fallos se responden en el idioma que ya se conoce

Hoy `atenderMensaje` y `atenderBoton` responden `REINTENTAR` / `NO_GUARDADO` con un `onErrorResume`
exterior, que no sabe quién es el usuario. Se mueve: la rama de un chat vinculado (`vinculado(...)`)
captura su propio fallo y responde `REINTENTAR` en el idioma del usuario; el `onErrorResume` exterior
queda para lo que falla antes (anotar el update, leer el chat) y usa el idioma de Telegram. El botón
ya captura sus fallos dentro de `resolverGrupo` y `desvincular`, con el usuario a mano.

### 5. Los textos van a `messages*.properties` con claves `telegram.…`, y `TextosDelBot` se instancia por idioma

Una clave por texto, con su línea en los dos archivos (los botones bajo `telegram.boton.…`, los
plurales como dos claves `.uno` / `.varios`, como `asistente.registro.uno`). Los españoles se copian
tal cual, con sus tildes. Con argumentos, `MessageFormat` toma el apóstrofo como comilla: los ingleses
van sin contracciones, y los tests comparan el texto inglés completo.

`TextosDelBot` deja de ser estático: el caso de uso crea `new TextosDelBot(textos, idioma)` por
respuesta, y la clase da tanto lo que hoy arma (`registro`, `saldo`, `movimientos`, `confirmados`)
como las respuestas fijas (`sinVincular()`, `reintentar()`, `desvinculado()`…), que reemplazan a las
constantes. El formato de los montos sigue a `idioma`: `Locale.US` para `en`, `es-CO` para el resto,
como `AssistantUseCase.dinero`.

Descartado: **una clase Java con los textos de los dos idiomas**, por la misma razón que en FIN-200:
abriría un segundo lugar para las traducciones.

### 6. El teclado lleva sus textos

`TecladoDelBot.PedirContacto`, `ConfirmarDesvinculacion` y `ConfirmarODescartar` ganan los textos de
sus botones como campos (`PedirContacto(String compartir)`,
`ConfirmarDesvinculacion(String desvincular, String cancelar)`,
`ConfirmarODescartar(UUID grupo, String confirmar, String descartar)`), y dejan de ser constantes las
dos que lo eran. `TelegramBotApiAdapter` solo los dibuja. `NINGUNO` y `QUITAR` siguen igual.

Descartado: **que `RespuestaDelBot` lleve el `Locale` y el adapter resuelva los botones**. Partiría
la decisión de los textos entre `application/` e `infrastructure/`, cuando `TecladoDelBot` ya dice
que el adapter solo decide cómo se dibuja.

## Risks / Trade-offs

- [Bruno no ve el texto que envía el bot] → los tests de `AtenderUpdateUseCase`,
  `ChatDesvinculadoUseCase` y `TextosDelBot` resuelven los textos con `TextosReales.puerto()` y
  comparan cada texto inglés y español completo. La lectura de `u.language` la cubre una corrida nueva
  de `docs/verificaciones-manuales.md` con los stubs, que mira el idioma en el log del stub; si la
  consulta se rompe, ya falla `bruno/telegram/` (ningún chat vinculado respondería).
- [Un apóstrofo en un texto inglés con argumentos desaparece en silencio] → sin contracciones, y los
  tests comparan el texto completo.
- [La firma de `TelegramUnlinkPort` cambia en el core] → un solo llamador (`UserUseCase.avisar`) y un
  solo adapter; `UserUseCaseTest` verifica el idioma que pasa.
