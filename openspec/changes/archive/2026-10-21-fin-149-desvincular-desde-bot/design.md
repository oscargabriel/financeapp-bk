# Design

## Context

- `AtenderUpdateUseCase` decide qué contesta el bot. Un mensaje de un chat vinculado va al asistente
  salvo `/start` o un contacto (`MensajeDeTelegram.esStart`). Un botón se resuelve en `resolverGrupo`,
  que solo reconoce `confirmar:<uuid>` y `descartar:<uuid>`; lo demás no hace nada más que cerrar la
  espera.
- FIN-148 desvincula desde la cuenta: `UserR2dbcAdapter.DESVINCULAR_TELEGRAM` limpia el chat y el core
  avisa al bot por `TelegramUnlinkPort` → `TelegramUnlinkAdapter` (`puente/`) → `ChatDesvinculadoPort`,
  que olvida la conversación de Telegram y envía el aviso, sin terminar nunca en error.
- `ChatsVinculadosPort` (`TelegramChatR2dbcAdapter`) ya lee y escribe `finance.users.telegram_chat_id`
  con consultas propias del módulo (design.md de FIN-60, decisión 1).

## Goals / Non-Goals

**Goals:**
- Un solo lugar decide qué pasa después de desvincular un chat, venga de donde venga: el aviso y el
  olvido no se escriben dos veces.

**Non-Goals:**
- Cambiar el camino de FIN-148 o el endpoint `DELETE /api/users/me/telegram`.

## Decisions

### 1. Quitar el chat por `ChatsVinculadosPort`, no por el core

`ChatsVinculadosPort` gana `desvincular(UUID usuario, long chatId)`, y `TelegramChatR2dbcAdapter` lo
cumple con `UPDATE finance.users SET telegram_chat_id = NULL WHERE id = :id AND telegram_chat_id =
:chatId`. No toca `phone` ni `registration_allowlist`.

Descartado: un puerto de salida nuevo de `telegram` cumplido en `puente/` con `UserPort.unlinkTelegram`
del core (`removePhone = false`). Reutilizaría el SQL de FIN-148 y su aviso, pero haría un viaje
telegram → core → telegram por algo que el módulo ya resuelve con su propia tabla, y ataría el bot al
`SavedProfile` del perfil web. El issue nombra `ChatsVinculadosPort` para esto.

La condición `telegram_chat_id = :chatId` evita quitar un chat que el usuario haya vuelto a vincular en
otro lado entre el toque y el `UPDATE`.

### 2. El aviso y el olvido salen de `ChatDesvinculadoPort`

Tras quitar el chat y los botones, `AtenderUpdateUseCase` llama a `ChatDesvinculadoPort.atender(usuario,
chatId)`, que envía el aviso de FIN-148 y olvida la conversación. El botón no devuelve otra respuesta.

Descartado: que `AtenderUpdateUseCase` llame a `AsistenteDelBotPort.olvidarConversacion` y devuelva
`ChatDesvinculadoUseCase.DESVINCULADO` como respuesta. Funciona, pero copia el orden y el manejo de
errores del olvido; con un cambio en uno, el otro se quedaría atrás. AGENTS.md admite que un caso de
uso consuma el puerto de entrada de otro con lógica propia.

### 3. Los botones no llevan el id del usuario

Los datos son `desvincular:confirmar` y `desvincular:cancelar`. El usuario sale del chat vinculado,
como con Confirmar y Descartar. Un botón viejo, tocado después de vincular el chat a otra cuenta,
desvincula la cuenta actual del chat; es la misma persona en su chat privado, y vuelve a vincular
compartiendo el contacto.

Descartado: `desvincular:<usuarioId>` y rechazar si no coincide. Agrega un texto y un caso para algo que
solo puede hacer el dueño del chat sobre su propio chat.

### 4. Los errores del botón Desvincular

Si `desvincular` falla, el botón responde `REINTENTAR` y deja los botones; el `onErrorResume` externo
de `atenderBoton` respondería `NO_GUARDADO`, que habla de movimientos. Quitar los botones y el aviso no
pueden fallar hacia afuera: los dos ya se tragan sus errores.

## Risks / Trade-offs

- [El aviso sale antes de que el usuario vea que los botones se fueron, o los botones quedan si
  `editMessageReplyMarkup` falla] → El aviso ya dice qué pasó; un segundo toque llega con el chat sin
  vincular y recibe el texto de chat sin vincular, sin tocar nada.
- [El comando no aparece en el menú de Telegram] → Se escribe a mano; registrarlo es configuración del
  bot (fuera de alcance en proposal.md).
