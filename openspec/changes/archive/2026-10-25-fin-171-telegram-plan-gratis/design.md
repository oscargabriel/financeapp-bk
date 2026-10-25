# Design

## Context

`AtenderUpdateUseCase` resuelve el usuario del chat con `ChatsVinculadosPort.usuarioDelChat` y, si
lo hay, decide en `vinculado` (mensajes) o `resolverBoton` (botones); si no, en `sinVincular`, que
llama a `ChatsVinculadosPort.vincular(chatId, telefono)`. Ese método busca el usuario por teléfono
(`USUARIO_CON_EL_TELEFONO`) y guarda el chat en una sola transacción. El plan efectivo solo lo
calcula `ResolvePlanPort` del core (FIN-31), y `telegram` no puede importar el core.

## Goals / Non-Goals

**Goals:**
- Que el plan se mire en cada update, en un solo lugar del caso de uso, sin copiar la regla de la
  cortesía.

**Non-Goals:**
- Cambiar el esquema o la forma del perfil: `telegramLinked` sigue saliendo de la misma regla.

## Decisions

### 1. Un puerto de salida propio que responde si hay acceso total

`telegram/domain/port/out/PlanDelBotPort` con `Mono<Boolean> accesoTotal(UUID usuario)`, cumplido por
`puente/PlanDelBotAdapter`, que llama a `ResolvePlanPort.effective` y compara con `Plan.PAID`. Es lo
que `AGENTS.md` prevé para FIN-171.

- Descartado: devolver el `Plan` del core. `telegram` tendría que importar el enum del core, o copiarlo;
  al bot solo le importa una pregunta de sí o no, y el puente traduce.
- Descartado: filtrar por cortesía en el SQL de `usuarioDelChat`. Copia la regla del plan en SQL,
  que `AGENTS.md` prohíbe, y además un gratis caería en *chat sin vincular* y recibiría el texto con el
  botón, cuando el epic pide silencio.

### 2. El plan se mira después de resolver el chat, antes de cualquier otra regla

En `responder(MensajeDeTelegram)` y `responder(BotonDeTelegram)`, el usuario que devuelve
`usuarioDelChat` pasa por `accesoTotal` antes de `vinculado` o `resolverBoton`. Sin acceso total, la
respuesta es vacía: `atenderMensaje` y `atenderBoton` ya no envían nada con una respuesta vacía. La
rama de vinculado se arma con `Mono.defer`, para que ni `asistente.atender` ni `bot.descargar` se
llamen al ensamblar. Un chat no vinculado no consulta el plan.

El log deja `Chat {} de un usuario sin acceso total: no se responde` con el chat y el id del usuario,
en `info`, sin teléfono ni texto.

Un fallo de `accesoTotal` cae en el `onErrorResume` que ya existe: `REINTENTAR` en un mensaje,
`NO_GUARDADO` en un botón. No se agrega un manejo propio.

- Descartado: mirar el plan dentro de cada rama (asistente, comandos, botones). Son siete salidas y
  una nueva lo olvidaría; el criterio pide silencio para todo.

### 3. Un botón de un gratis cierra la espera y nada más

`atenderBoton` cierra la espera (`answerCallbackQuery` sin texto) antes de resolver el chat, y así
sigue. No es una respuesta en el chat: sin ella, el cliente de Telegram deja el botón con el reloj
hasta que vence. Los botones del mensaje no se quitan, así que al volver a pago el grupo se puede
confirmar desde el mismo mensaje, como pide «vuelven intactos».

- Descartado: no cerrar la espera para un gratis. Haría falta resolver el chat y el plan antes de
  cerrarla, y el usuario vería el botón colgado sin ganar nada.

### 4. Vincular lee el usuario por teléfono antes de vincular

`ChatsVinculadosPort` suma `Mono<UsuarioDelBot> usuarioConElTelefono(String telefono)`, que reusa
`USUARIO_CON_EL_TELEFONO` sin escribir. `sinVincular` lo llama primero; si no hay usuario, sale
`NO_VINCULADO` como hoy; si lo hay y no tiene acceso total, `SIN_ACCESO_TOTAL` («Telegram requiere
acceso total.», `TecladoDelBot.QUITAR`); si lo tiene, `vincular(chatId, telefono)` sin cambios.

- Descartado: pasar el plan a `vincular` para que decida dentro de la transacción. El adapter R2DBC
  llamaría a otro módulo dentro de su transacción, o el caso de uso le pasaría una función: las dos
  mezclan la persistencia con una regla de otro módulo.
- Descartado: vincular y desvincular si resulta gratis. Escribe dos veces y deja el chat vinculado un
  instante.

Que la lectura y la vinculación no estén en la misma transacción se acepta (ver *Risks*).

El texto lleva punto final como los demás del bot, y quita el botón como `NO_VINCULADO`: con el botón
puesto el usuario lo tocaría otra vez sin resultado. Para volver a intentarlo tras subir de plan
escribe cualquier cosa y recibe el botón de chat sin vincular.

### 5. Bruno observa el silencio por los pendientes y el perfil

El stub de Telegram solo loguea lo que envía, así que Bruno no ve el silencio: lo ve por sus efectos.
`telegram-gratis@financeapp.local` (Bea, `+573009990007` admitido, chat 777020 ya guardado, sin
cortesía) manda un texto que el stub del asistente registraría, y sus pendientes siguen vacíos; su
perfil sigue con `telegramLinked` `true`. Después desvincula desde el perfil y comparte su contacto
desde el mismo chat, y el perfil sigue en `false`. La vuelta a pago no tiene API (dar una cortesía es
SQL a mano), así que la fija `AtenderUpdateUseCaseTest` con dos updates seguidos y el plan cambiando
entre ellos.

## Risks / Trade-offs

- [Un usuario baja a gratis entre `usuarioConElTelefono` y `vincular`] → el chat queda vinculado,
  pero el siguiente update ya no recibe respuesta, porque el plan se mira en cada uno. Es el mismo
  estado de quien baja a gratis con el chat vinculado, que el epic acepta.
- [Una consulta más por update de un chat vinculado] → `ResolvePlanPort` es una lectura por id de
  `finance.courtesies`; el chat web ya la paga en cada petición restringida.
- [El texto «Telegram requiere acceso total.» dice algo del dueño del teléfono] → solo sale con el
  contacto propio, que Telegram firma con el `user_id` del que escribe, y con un teléfono que ya
  vincularía: no revela nada a un tercero.
