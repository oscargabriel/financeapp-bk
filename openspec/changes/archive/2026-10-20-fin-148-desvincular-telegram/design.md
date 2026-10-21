# Design

## Context

El chat vive en `finance.users.telegram_chat_id`. Lo escriben dos módulos: `telegram`
(`TelegramChatR2dbcAdapter`, al vincular) y `core` (`UserR2dbcAdapter.ACTUALIZAR_PERFIL`, que lo
limpia si cambia el `phone`). «Vinculado» es chat guardado más `phone` en la lista de admitidos, la
misma regla en `PERFIL_ACTIVO` y en `USUARIO_DEL_CHAT`. La conversación del asistente (FIN-136) es
de `ia`, por usuario y canal, en `ConversationPort`. Enviar al chat es `BotDeTelegramPort.enviar`.

Desvincular desde la cuenta necesita los tres módulos: `core` limpia la fila, `telegram` avisa e `ia`
olvida. Ninguno importa a otro (AGENTS.md, *Módulos*).

## Goals / Non-Goals

**Goals:** el endpoint del perfil, el aviso al chat en las dos vías de la cuenta (endpoint y `PATCH`),
el olvido de la conversación de Telegram, y dejar el aviso y el olvido listos para que FIN-149 los
llame desde el bot.

**Non-Goals:** el comando `/desvincular` (FIN-149), la pantalla (FIN-150), la lista de admitidos.

## Decisions

### 1. Contrato: `DELETE /api/users/me/telegram?removePhone=`, 200 con el perfil

El recurso es la vinculación del usuario, y quitarla es un `DELETE`. La opción de borrar el celular
es un solo booleano, que va como query param porque un `DELETE` con cuerpo no lo garantizan todos
los clientes. Responde 200 con el perfil para que el front pinte `telegramLinked` y `phone` sin otro
`GET`. Es idempotente: sin chat vinculado responde igual.

`removePhone` se parsea a mano, como los demás query params: `true` o `false` sin distinguir
mayúsculas; cualquier otro valor es 400 `VALIDATION_ERROR` en `removePhone`. Ausente es `false`.

Descartadas:
- `POST /api/users/me/telegram/unlink` con `{"removePhone": true}`: verbo en la ruta y un cuerpo
  para un solo flag.
- Un campo nuevo en `PATCH /api/users/me`: mezcla una acción con la edición del perfil y choca con
  la regla del parche vacío.
- 204: obliga al front a pedir el perfil otra vez.

### 2. El endpoint vive en `core`; el aviso y el olvido son de `telegram`

`core` es dueño de `users` y del `PATCH`, que también tiene que avisar: las dos vías salen de
`UserUseCase`. El recorrido:

```
UserUseCase ──TelegramUnlinkPort (core, salida)──▶ TelegramUnlinkAdapter (puente)
   ──ChatDesvinculadoPort (telegram, entrada)──▶ ChatDesvinculadoUseCase
        ├─ AsistenteDelBotPort.olvidarConversacion ──▶ AsistenteDelBotAdapter (puente)
        │      ──ForgetConversationPort (ia, entrada)──▶ ForgetConversationUseCase ──▶ ConversationPort.delete(TELEGRAM)
        └─ BotDeTelegramPort.enviar(chat, DESVINCULADO)
```

`telegram` decide qué pasa cuando un chat se desvincula (avisar y olvidar). FIN-149 desvincula desde
el bot y llama al mismo caso de uso, sin repetir la secuencia.

Descartadas:
- El endpoint en `telegram`: borrar el `phone` es de `core`, y el `PATCH` seguiría necesitando
  cruzar de `core` a `telegram`.
- Que el puente llame por separado al aviso de `telegram` y al olvido de `ia`: FIN-149 tendría que
  repetir esa secuencia dentro de `telegram`, y las dos copias se separarían.
- Agregar `olvidar` a `AssistantPort`: es el puerto del controlador del asistente, con una operación
  por endpoint (AGENTS.md). El olvido es lógica que usa otro módulo, así que va con su propio puerto
  y caso de uso, como `ResolveExchangeRatePort`.

**Cambia AGENTS.md**: hoy `puente/` conecta `ia` y `telegram` con el core, y `telegram` con `ia`. Con
este change también conecta el core con `telegram`: `core` declara un puerto de salida y el puente lo
cumple llamando a un puerto de entrada de `telegram`. La fila de `puente/` en *Módulos* se actualiza
(tarea 3.3).

### 3. El chat desvinculado sale del mismo `UPDATE`, con `RETURNING old.*`

Para avisar hace falta el chat que había antes de limpiarlo. PostgreSQL 18 (local 18.6 y Neon)
permite `old.` en `RETURNING`, así que la sentencia que limpia devuelve también:

```sql
CASE WHEN new.telegram_chat_id IS NULL
      AND old.telegram_chat_id IS NOT NULL
      AND EXISTS (SELECT 1 FROM finance.registration_allowlist a WHERE a.entry = old.phone)
     THEN old.telegram_chat_id END AS unlinked_chat_id
```

Solo trae chat si estaba **vinculado** con la regla de siempre: un chat guardado con un `phone` sin
admitir ya contaba como sin vincular, y no recibe aviso. Va en `ACTUALIZAR_PERFIL` y en la sentencia
nueva `DESVINCULAR_TELEGRAM`:

```sql
UPDATE finance.users
   SET telegram_chat_id = NULL,
       phone = CASE WHEN :removePhone THEN NULL ELSE phone END
 WHERE id = :id AND deleted_at IS NULL AND is_active
RETURNING <columnas del perfil>, <unlinked_chat_id>
```

Sin fila, el usuario no está activo: el caso de uso responde el mismo 401 que `get`. El `UPDATE`
corre aunque no haya nada que limpiar, y `trg_users_updated_at` mueve `updated_at`: se acepta, para
no distinguir con otra consulta.

El repositorio devuelve un modelo nuevo de `core`, `SavedProfile(UserProfile profile, Long
unlinkedChatId)`, desde `updateProfile` y `unlinkTelegram`. `UserProfile` no gana el campo: el id
del chat no sale nunca en la respuesta (spec `usuarios`, *Forma del perfil*).

Descartadas:
- `SELECT` y después `UPDATE`: dos sentencias, transacción y una carrera con otra vinculación entre
  medias.
- Subconsulta `FOR UPDATE` en el `FROM` del `UPDATE`: funciona antes de la 18, pero es más difícil de
  leer, y las dos bases ya están en 18.

### 4. El aviso se espera y sus fallos se tragan en dos lugares

Se espera el envío antes de responder: en Cloud Run la CPU se restringe después de la respuesta, y un
envío suelto podría no salir nunca. Lo acota `telegram.timeout` (5 s por defecto).

- `ChatDesvinculadoUseCase` hace los dos pasos por separado: olvidar y después enviar, cada uno con
  `onErrorResume` que loguea solo el tipo del error. Un olvido fallido no impide el aviso.
- `UserUseCase` envuelve la llamada a `TelegramUnlinkPort` en `onErrorResume`: es quien garantiza
  que la respuesta no cambia, y no conoce lo que hay detrás del puerto.

### 5. Texto del aviso, sin botones

`DESVINCULADO` en `ChatDesvinculadoUseCase`: «Este chat se desvinculó de tu cuenta de FinanceApp.
Para volver a vincularlo, escríbeme y comparte tu número.», con `TecladoDelBot.NINGUNO`. Es el mismo
para las tres vías, incluida la del bot (FIN-149). El botón de compartir no va aquí: si se borró el
celular, no vincularía, y el mensaje siguiente ya lo ofrece (`SIN_VINCULAR`).

## Risks / Trade-offs

- [El `PATCH` y el `DELETE` tardan hasta `telegram.timeout` si Telegram no responde] → Solo cuando
  había chat vinculado, y es una acción poco frecuente.
- [`RETURNING old.*` ata la consulta a PostgreSQL 18] → Las dos bases ya están en 18; bajar de versión
  no está previsto.
- [`ia` copia reglas del core] → No aplica: el olvido no lee nada del core.
