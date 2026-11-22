# Design

## Context

Ver `proposal.md` para el porqué. Hoy `AssistantUseCase.atender` lee la conversación de la aclaración
(`ConversationPort`), llama al modelo y, en `recordar`, la guarda solo si un alta pide aclaración y la
borra con cualquier otro resultado. Los pendientes que registró se ven después solo por su grupo
(`PendingApprovalPort.approveGroup`/`rejectGroup`, que ya actúan sobre «lo que sigue pendiente») y por
`PATCH /api/transactions/{id}` (`TransactionPort.update`), que corrige un pendiente con todas sus reglas,
cuotas incluidas. El modelo y el contrato de la tarea están decididos: tabla
`finance.assistant_pending_groups` con clave `(user_id, channel)`, `transaction_ids UUID[]` en el orden
del registro, sin FK a `transactions`, y el `intent` `UPDATE_TRANSACTIONS`.

## Goals / Non-Goals

**Goals:** que la corrección use las reglas del `PATCH` sin copiarlas; que sea todo o nada por mensaje;
que el modelo siga sin ver ids.

**Non-Goals:** confirmar o descartar por número (FIN-270); cambiar el tipo o la cuenta destino; tocar la
conversación de la aclaración más allá de lo que ya hace.

## Decisions

### 1. Los pendientes del grupo se leen con una consulta propia de `ia`

`AsistenteGrupoR2dbcAdapter` lee la fila del grupo y, aparte, los pendientes de esos ids:
`t.user_id = :userId AND t.id = ANY(:ids) AND t.status = 'PENDING'`, con los nombres de la cuenta, la
cuenta destino y la categoría por `JOIN`, y `a.type = 'CREDIT'` para saber cuáles son de tarjeta. El caso
de uso numera por la posición en `transaction_ids` (+1) y salta los que no vuelven.

Descartado: pedirlos al core por un puente con `TransactionPort.pending`. Trae todos los pendientes del
usuario, sin nombres, y obligaría a resolverlos con las listas de cuentas activas: una cuenta desactivada
después del registro se quedaría sin nombre. `ia` ya lee con consultas propias que copian reglas del core
(AGENTS.md); esta copia «pendiente = `PENDING` del usuario», y `bruno/assistant/` la ejerce.

### 2. La corrección escribe con el `PATCH` del core, todo o nada, en un puente

Puerto nuevo de `ia`, `PendingCorrectionPort.correct(userId, List<PendingCorrection>)`, y su adapter
`puente/CorreccionDelAsistenteAdapter`: arma un `UpdateTransactionCommand` por corrección (solo los
campos que trae; `type`, `destinationAccountId` y `destinationAmount` en `null`) y llama
`TransactionPort.update` en orden, dentro de un `TransactionalOperator` propio
(`TransactionalOperator.create(txManager)`, el constructor explícito que AGENTS.md admite). El
`TransactionalOperator` de `TransactionR2dbcAdapter` se une a la transacción en curso, así que si la
segunda falla la primera se revierte.

Descartado: una operación nueva del core que corrija varios. `TransactionPort` es el puerto del
controller (una operación por endpoint) y el core no abre transacciones en `application/`: haría falta un
caso de uso nuevo con su puerto para un solo consumidor. Descartado también llamar `update` uno a uno sin
transacción: «a 3 cuotas» con una tarjeta sin días dejaría la otra con cuotas, contra el criterio 5.

### 3. El caso de uso resuelve antes de escribir; el core decide las reglas del movimiento

Antes de llamar al puerto, `AssistantUseCase` resuelve cada llamada contra el grupo y el usuario, y el
primero que no se pueda pide aclarar sin escribir nada (como `crear`):

- el número: tiene que estar entre los pendientes del grupo; sin número, si la llamada solo trae
  `cuotas`, va a todos los gastos pendientes de tarjeta (ninguno: aclaración); si trae otra cosa y hay un
  solo pendiente, va a ese; si hay varios, pide el número;
- la cuenta con `DelUsuario.cuenta(cuenta, cuentaDicha, …)` y la categoría con `categoriaPara` del tipo
  del pendiente, igual que el alta; una categoría para una transferencia es aclaración;
- monto, descripción y cuotas con los mismos validadores del alta, salvo que en las cuotas 1 se conserva
  como 1: en el `PATCH`, `null` es «no cambia» y 1 es lo que devuelve el gasto a una cuota;
- la fecha como en el alta (12:00 del día en la zona del reloj), salvo hoy, que va como el instante
  actual: en el `PATCH`, vacío no significa «ahora»;
- una llamada sin ningún campo pide qué cambiar;
- un campo resuelto igual al que ya tiene el pendiente (el nombre de la cuenta o la categoría, el monto,
  la descripción, el día en la zona del reloj, las cuotas con `null` igual a 1) se quita de la llamada; la
  llamada que queda sin campos se quita, y si no queda ninguna es la aclaración de qué cambiar, sin llamar
  al puerto. El mensaje nombra solo los números que cambiaron. Contra Gemini, reenviar la foto de un
  recibo recordado daba `corregir_movimiento` con los mismos datos y «Corregí los movimientos 1, 2.» sin
  cambiar nada.

Lo que depende del movimiento guardado (moneda de la cuenta, reglas de las cuotas, saldo) lo decide el
`PATCH`. Su rechazo llega como `CorreccionRechazadaException(posicion, causa)`, excepción nueva de
`ia/domain/exceptions/` que el puente arroja con la posición de la corrección: `INVALID_INPUT` y
`CONFLICT` son aclaración con «Movimiento N:» y los motivos (`descripciones`), y `NOT_FOUND` (se descartó
en medio) es la aclaración de «ya no está pendiente». Otro error sale como hoy.

Tras escribir, se vuelven a leer los pendientes del grupo para la respuesta: trae los nombres y el estado
reales, también si algo se confirmó en medio.

### 4. Una función nueva, `corregir_movimiento`

Argumentos, ninguno obligatorio: `numero`, `cuenta`, `cuenta_dicha`, `categoria`, `monto`,
`descripcion`, `fecha`, `cuotas`. Una llamada por movimiento; «a 3 cuotas» sin número es una sola llamada
sin `numero`. En `FuncionesDelAsistente.decision`, si hay alguna `crear_movimiento` gana el alta, como
gana a una consulta; si no, todas las `corregir_movimiento` en orden son `CorregirMovimientos`.

Descartado: un `numero` en `crear_movimiento`. Mezcla dos operaciones con reglas distintas (en el alta
falta la cuenta; en la corrección todo es opcional) y el contrato pide un `intent` aparte para que el chat
no cuente la corrección como un registro.

La sección del grupo va al final de la instrucción, como la de la aclaración (decisión de FIN-136), en
`asistente/grupo-recordado.txt`, con reglas en viñetas y no numeradas para no chocar con las de
`instrucciones.txt`. La regla 1 de `instrucciones.txt` suma «corregir los movimientos del último
registro». El modelo recibe cada pendiente como `AssistantContext.PendienteDelGrupo` (número, tipo, monto,
moneda, cuentas, categoría, descripción, día en la zona del reloj y cuotas), sin id por construcción.

**Una foto o un audio no reciben el grupo, y la función va solo con el grupo.** Contra Gemini, con el
grupo de un recibo recordado, reenviar la misma foto dio `corregir_movimiento` 9 de 9 veces; una viñeta
de prompt que lo prohibía lo empeoró y se quitó. La decisión no depende del modelo: el caso de uso arma el
contexto con `grupo` vacío si el mensaje trae imágenes o audio, y `GeminiAssistantAdapter` declara
`corregir_movimiento` solo si `contexto.grupo()` no está vacío. El grupo no se toca: si ese mensaje no
registra, el siguiente de texto lo vuelve a recibir; si registra, el alta lo reemplaza como siempre. Lo
probado contra Gemini corrige en un mensaje de texto aparte («el 1 en Salud» tras la foto).

### 5. Cuándo se recuerda, se renueva y se olvida

`recordar` decide las dos memorias por la decisión del modelo y la respuesta:

| Decisión | Respuesta | Conversación | Grupo |
|---|---|---|---|
| `CrearMovimientos` | `CREATE_TRANSACTION` | se borra | se guarda el nuevo, con `updated_at` ahora |
| `CrearMovimientos` | `NEEDS_CLARIFICATION` | se guarda | se borra |
| `CorregirMovimientos`, con grupo | `UPDATE_TRANSACTIONS` o `NEEDS_CLARIFICATION` | se borra | se guarda el mismo con `updated_at` ahora; se borra si es `UPDATE_TRANSACTIONS` con `transactions` vacía |
| `CorregirMovimientos`, sin grupo | aclaración | se borra | nada |
| Consulta o sin función | cualquiera | se borra | nada |

Una falla del modelo no llega a `recordar`. El vencimiento se decide al leer con el `Clock` y
`ConversacionProperties.vence` (el mismo plazo, como dice la tarea); un grupo sin pendientes se trata como
ausente al leer. Ni el vencido ni el vacío se borran al leer: los reemplaza o los borra el siguiente
mensaje que los toca, como con la conversación.

Desvincular Telegram no olvida el grupo: la decisión del epic no lo pide, y el grupo es del usuario
(`user_id`), así que otra cuenta que vincule ese chat no lo ve.

### 6. El bot: una respuesta propia para la corrección

`RespuestaDelAsistente.Correccion(mensaje, grupo, movimientos)`, que `AsistenteDelBotAdapter` arma para
`UPDATE_TRANSACTIONS`. `TextosDelBot.correccion` usa el `mensaje` como cabecera y `recortado` con los
bloques del registro y el cierre de «Si no los confirmas aquí…»; `AtenderUpdateUseCase` le pone los
botones del grupo si la lista no está vacía. Los botones existentes ya actúan sobre lo que siga pendiente
(`approveGroup`), así que los del mensaje del registro sirven tras corregir sin cambios.

### Casos borde de la transición

- **Escritura concurrente sobre la misma fila.** Si el pendiente se confirma entre la lectura y el
  `PATCH`, el `PATCH` corrige el confirmado, como lo haría desde la web, y el core ajusta el saldo; unas
  cuotas de 2 o más sobre él las rechaza el core (solo gasto pendiente) y es aclaración. Si se descartó,
  es `NOT_FOUND` y aclaración, y la transacción revierte las demás. Dos correcciones a la vez sobre el
  mismo pendiente: gana la última por campo, como dos `PATCH`.
- **Fecha comparada en la zona del usuario.** La regla de fecha futura de las cuotas la aplica el
  `PATCH` en la zona del perfil. La fecha que dice el usuario se resuelve como en el alta: el modelo la
  calcula contra `hoy` y el caso de uso la pone a las 12:00; no se agrega otra comparación.
- **Una referencia que se desactiva.** Corregir hacia una cuenta desactivada o una categoría borrada es
  aclaración, porque `DelUsuario` solo conoce las activas. Corregir otro campo de un pendiente cuya cuenta
  se desactivó funciona: el `PATCH` no revalida lo que no trae. La lista la sigue nombrando, porque la
  consulta del grupo no filtra por activa.
- **Un lote que falla a medias.** El `TransactionalOperator` del puente revierte todo; lo prueba
  `bruno/assistant/corregir-cuotas-a-medias.yml`.

## Risks / Trade-offs

- [Si la app llega a Neon antes que la tabla, toda petición al asistente falla al leer el grupo] → el
  `update/` se aplica antes de desplegar, y su encabezado lo dice.
- [El modelo llama `corregir_movimiento` sin grupo, o con números inventados] → el caso de uso lo resuelve
  contra el grupo real y aclara; la verificación manual contra Gemini lo mira.
- [Con el grupo en la instrucción, el modelo lee un registro nuevo como corrección] → la función y la
  sección solo van con grupo y en mensajes de texto (decisión 4), y una corrección que no cambia nada es
  aclaración (decisión 3). Si el modelo igual llama `corregir_movimiento` sin grupo (el stub puede), la
  respuesta es la aclaración de «no hay movimientos recientes».
- [Corregir por foto («el 1 era este», con la foto) no se puede] → se dice en texto; la foto siempre
  registra.

## Migration Plan

`docs/database/update/20261107_01_grupo_del_asistente.sql` crea la tabla vacía; no modifica tablas, así
que en local basta con correrlo, sin recargar datos. En Neon va **antes** de desplegar la app. Rollback:
`DROP TABLE finance.assistant_pending_groups;` tras revertir la app.
