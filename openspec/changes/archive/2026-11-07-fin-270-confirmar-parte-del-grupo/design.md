# Design

## Context

Ver `proposal.md` para el porqué. Desde FIN-269, `AssistantUseCase` recuerda el grupo del último registro
(`RememberedGroupPort`), lo pasa al modelo con `corregir_movimiento` solo en mensajes de texto, resuelve
cada llamada contra los pendientes vigentes (`GrupoVigente`) y escribe por `PendingCorrectionPort`, cuyo
puente (`CorreccionDelAsistenteAdapter`) hace los `PATCH` dentro de un `TransactionalOperator`. `recordar`
renueva el grupo tras una corrección y lo borra si la respuesta trae `transactions` vacía. El bot ya
muestra `UPDATE_TRANSACTIONS` con la lista y los botones, y sin pendientes solo el `message`
(`AtenderUpdateUseCase.respuesta`). El core ya tiene `PendingApprovalPort.approveBatch` (no es todo o
nada, saldo en el orden de los ids, cuotas incluidas) y `rejectBatch` (todo o nada).

## Goals / Non-Goals

**Goals:** confirmar y descartar con las reglas del core sin copiarlas; que corregir, descartar y confirmar
en un mensaje se apliquen en un orden fijo y que una corrección o un descarte fallido no deje nada a
medias; que el modelo siga sin ver ids.

**Non-Goals:** tocar el core ni el bot; botones por movimiento; confirmar fuera del grupo recordado.

## Decisions

### 1. Dos funciones con `numeros` y `excepto`

`confirmar_movimientos` y `descartar_movimientos`, cada una con `numeros` y `excepto`, los dos `array` de
`integer` y opcionales. El conjunto es `numeros` (o todos los que siguen pendientes, si no viene) menos
`excepto`. «confirma el 1 y el 3» → `numeros [1, 3]`; «guarda todos menos el 2» → `excepto [2]`;
«confirma todos» → sin argumentos.

Descartado: una sola función `resolver_movimientos` con un argumento `accion`. Un enum más que el modelo
puede equivocar, y «confirma el 1 y descarta el 2» serían dos llamadas a la misma función con acciones
distintas; con dos nombres la intención queda en el nombre, como en `crear_movimiento`. Descartado también
agregar `confirmar: true` a `corregir_movimiento`: «confirma todos» no corrige nada y `corregir_movimiento`
sin campos ya es «dime qué cambiar».

`FuncionesDelAsistente.texto` solo lee escalares; se agrega `numeros(args, campo)`, que devuelve la lista
como textos (un número suelto en vez de un arreglo cuenta como lista de uno) y la valida el caso de uso,
como el resto de los argumentos.

### 2. Una decisión para todo lo que actúa sobre el grupo

`AssistantDecision.CorregirMovimientos(correcciones)` pasa a
`ActuarSobreElGrupo(correcciones, confirmaciones, descartes)`, con `Seleccion(numeros, excepto)` para las
dos últimas. `FuncionesDelAsistente.decision`: si hay algún `crear_movimiento` gana el alta; si no, todas
las `corregir_movimiento`, `confirmar_movimientos` y `descartar_movimientos` en una sola
`ActuarSobreElGrupo`; si no, la primera llamada, como hoy. `GeminiAssistantAdapter` declara las tres solo
con grupo (el filtro de `funcionesSinGrupo` pasa de un nombre a un conjunto).

Descartado: una decisión aparte por acción. «el 2 en Mercado y confirma todos» trae dos funciones en la
misma respuesta y `decision` hoy se queda con una sola familia; tendría que elegir y perdería la otra.

### 3. El orden y la transacción: corregir, descartar, confirmar, en un solo puente

`PendingCorrectionPort` pasa a `GroupChangesPort.apply(userId, GroupChanges)`, con
`GroupChanges(correcciones, descartar, confirmar)` (ids, en el orden del registro) y que devuelve
`GroupOutcome(failed)`, la lista de `FailedConfirmation(transactionId, errors)` con los `DomainError` del
core. Su puente, `CorreccionDelAsistenteAdapter` → `CambiosDelGrupoAdapter` (`git mv`), hace en un solo
`TransactionalOperator` los `PATCH` (como hoy, con `CorreccionRechazadaException(posicion, causa)`) y
`rejectBatch` si hay qué descartar (su `DomainException` sale como `DescarteRechazadoException(causa)`,
nueva en `ia/domain/exceptions/`); tras su commit, `approveBatch` si hay qué confirmar, cuyo `failed` pasa
a `GroupOutcome`.

Así una corrección o un descarte rechazados revierten los dos y no se confirma nada, y `approveBatch` lee
los pendientes ya corregidos porque corre después del commit: confirma «el 2 en Mercado» con Mercado y
valida el saldo con el monto corregido. `approveBatch` no lanza por un id que no se aprueba, así que lo
que falla por id sigue pendiente, como en `pending/approve`.

`approveBatch` va fuera de la transacción porque el core confirma cada compra en cuotas con su propio
`TransactionalOperator` (`TransactionR2dbcAdapter.confirmAll`): dentro de la del puente se uniría a ella,
y un error de dominio de una compra, que `approveBatch` absorbe en `failed`, la dejaría marcada para
rollback; el commit fallaría con `UnexpectedRollbackException` y se perdería el mensaje entero (hallazgo
de la revisión antes de archivar).

Descartado: puertos separados para corregir, descartar y confirmar, llamados en cadena desde el caso de
uso. Cada uno se confirmaría solo, y un descarte que falla en medio dejaría aplicada la corrección del
mismo mensaje, contra el todo o nada de FIN-269.

### 4. El caso de uso resuelve los números antes de escribir

`corregir` pasa a `actuar`. Con grupo vigente (si no, `asistente.grupo.sin-grupo`, o
`asistente.correccion.sin-grupo` si el mensaje trae alguna corrección): resuelve las correcciones como hoy
y cada selección contra `GrupoVigente.pendientes()`. Un número que no se lee como entero es
`asistente.grupo.cual`; uno que no está pendiente, `asistente.correccion.no-pendiente` (el mismo texto de
FIN-269). Un número que queda en descartar y también en confirmar o en una corrección es
`asistente.grupo.ambos`. Una selección que
queda vacía (todos los que nombra están en `excepto`) es `asistente.grupo.ninguno`. Sin correcciones con
cambios, ni descartes ni confirmaciones, sigue siendo `asistente.correccion.sin-cambios`. Varias llamadas
de la misma función se unen. Los ids van en el orden del registro, que es el que `approveBatch` usa para
el saldo. Confirmar un número que también se corrige vale; descartar uno que se corrige, no
(`asistente.grupo.ambos`, decisión del usuario en la revisión antes de archivar).

`DescarteRechazadoException` es `asistente.grupo.cambio-en-medio`. Tras escribir se releen los pendientes
del grupo, como en FIN-269.

### 5. El mensaje

Se arma por partes, en este orden y separadas por un espacio: lo corregido (`asistente.correccion.uno` o
`.varios`, como hoy), lo descartado (`asistente.grupo.descartado-uno`/`-varios`), lo guardado (los de
confirmar menos los de `failed`: `asistente.grupo.confirmado-uno`/`-varios`), una frase
`asistente.grupo.no-confirmado` por cada uno de `failed` con sus motivos (los textos de sus `DomainError`
unidos con «; », sin el punto final de cada uno para que no quede doble), y al final, solo si hubo
confirmar o descartar, `asistente.grupo.siguen` con los números o `asistente.grupo.nada-pendiente`. Una
respuesta que solo corrige sigue diciendo solo «Corregí el movimiento 1.».

Textos nuevos (`messages.properties` / `messages_en.properties`):

| Clave | es | en |
|---|---|---|
| `asistente.grupo.confirmado-uno` | `Guardé el movimiento {0,number,#}.` | `I saved entry {0,number,#}.` |
| `asistente.grupo.confirmado-varios` | `Guardé los movimientos {0}.` | `I saved entries {0}.` |
| `asistente.grupo.descartado-uno` | `Descarté el movimiento {0,number,#}.` | `I discarded entry {0,number,#}.` |
| `asistente.grupo.descartado-varios` | `Descarté los movimientos {0}.` | `I discarded entries {0}.` |
| `asistente.grupo.no-confirmado` | `No pude guardar el movimiento {0,number,#}: {1}.` | `I could not save entry {0,number,#}: {1}.` |
| `asistente.grupo.siguen` | `Siguen pendientes: {0}.` | `Still pending: {0}.` |
| `asistente.grupo.nada-pendiente` | `No queda nada pendiente de este registro.` | `Nothing from this record is pending anymore.` |
| `asistente.grupo.sin-grupo` | `No tengo movimientos recientes por confirmar o descartar. Los encuentras en Pendientes de la web.` | `I have no recent entries to save or discard. You can find them in Pending on the web.` |
| `asistente.grupo.cual` | `Dime los números de los movimientos. Siguen pendientes: {0}.` | `Tell me the entry numbers. Still pending: {0}.` |
| `asistente.grupo.ambos` | `El movimiento {0,number,#} no puede descartarse y a la vez corregirse o confirmarse.` | `Entry {0,number,#} cannot be discarded and also corrected or saved.` |
| `asistente.grupo.ninguno` | `Con eso no queda ningún movimiento por confirmar ni descartar. Siguen pendientes: {0}.` | `That leaves no entries to save or discard. Still pending: {0}.` |
| `asistente.grupo.cambio-en-medio` | `Uno de los movimientos cambió mientras respondía y no hice nada. Vuelve a intentarlo.` | `One of the entries changed while I was replying, so I left everything as it was. Please try again.` |

Los textos en inglés van sin apóstrofos, como los demás del archivo: un texto sin argumentos no pasa por
`MessageFormat` y uno con argumentos sí, así que `''` saldría doble en unos y `'` se perdería en otros.

### 6. Lo que recibe el modelo

`grupo-recordado.txt` suma dos viñetas: confirmar o guardar es `confirmar_movimientos` y descartar o
borrar es `descartar_movimientos`, con `numeros`, sin ellos para todos, y con `excepto` para «todos menos
el 2»; y una corrección y una confirmación en el mismo mensaje son las dos llamadas. La regla 1 de
`instrucciones.txt` pasa a «corregir, confirmar o descartar los movimientos del último registro cuando
aparecen abajo».

### 7. Recordar y el bot

`recordar` trata `ActuarSobreElGrupo` como hoy trata la corrección: con grupo, renueva `updated_at` o lo
borra si la respuesta es `UPDATE_TRANSACTIONS` con `transactions` vacía; la aclaración también lo renueva.
El bot no cambia: `UPDATE_TRANSACTIONS` ya es `RespuestaDelAsistente.Correccion`, y con la lista vacía
sale sin botones. Los botones del registro usan `approveGroup`/`rejectGroup`, que ya actúan sobre lo que
sigue pendiente.

### Casos borde de la transición

- **Escritura concurrente sobre la misma fila.** Si otra petición confirma o descarta un pendiente entre
  la lectura del grupo y la escritura: al confirmar, `approveBatch` lo deja en `failed` con `NOT_FOUND` y
  el mensaje dice que no se pudo guardar, sin aprobarlo dos veces; al descartar, `rejectBatch` falla, la
  transacción revierte todo y es `asistente.grupo.cambio-en-medio`; al corregir, como en FIN-269.
- **Fecha comparada en la zona del usuario.** Confirmar no compara fechas propias: el chequeo de saldo que
  `approveBatch` salta para un pendiente con fecha futura y la `purchaseDate` de las cuotas los decide el
  core en la zona del perfil, como en `pending/approve`.
- **Una referencia que se desactiva.** Una cuenta desactivada o una categoría borrada después del registro
  hacen fallar ese id en `approveBatch` y el mensaje lo dice; los demás se guardan. Descartar no mira la
  cuenta ni la categoría.
- **Un lote que falla a medias.** Corregir y descartar son todo o nada en la transacción del puente;
  confirmar es parcial por diseño (`approveBatch`), y lo que no se aprueba sigue pendiente sin mover
  saldos. Si `approveBatch` lanza (un error que no es de un id), las correcciones y los descartes ya
  quedaron guardados, y el error sale como cualquier error del asistente.

## Risks / Trade-offs

- [El modelo confunde «guarda el 2» con una corrección o con un alta] → las funciones solo van con grupo
  y en texto, y la verificación manual contra Gemini cubre las cuatro frases de la tarea.
- [Corregir y descartar se guardan antes de confirmar: si `approveBatch` lanza un error que no es de un
  id, lo corregido y lo descartado quedan] → es un error de infraestructura que el usuario ve, y el grupo
  sigue recordado con lo que quede pendiente; dentro de la transacción, un fallo por id de una compra en
  cuotas perdería el mensaje entero (decisión 3).
- [El `message` crece con varias fallas] → un mensaje del asistente no tiene tope propio, y el bot ya
  recorta con `recortado` los bloques de la lista, no el `message`; con los motivos del core, de una línea,
  no pasa del límite de Telegram con un grupo de recibo.
