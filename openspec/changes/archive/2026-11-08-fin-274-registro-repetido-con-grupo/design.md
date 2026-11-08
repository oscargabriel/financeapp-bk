# Design

## Context

Con un grupo recordado y un mensaje de texto, `AssistantUseCase.atender` le pasa al modelo los pendientes
numerados y `GeminiAssistantAdapter` agrega la sección de `grupo-recordado.txt` y declara
`corregir_movimiento`, `confirmar_movimientos` y `descartar_movimientos`. Si el modelo solo corrige,
`actuar` resuelve cada llamada contra el pendiente y quita los campos iguales al actual; si no queda
ningún cambio, ni confirmación, ni descarte, lanza la aclaración `asistente.correccion.sin-cambios`
(«Dime qué cambiar…») **antes de escribir nada**. Una llamada sin ningún campo da la misma aclaración
desde `resolver`. Un mensaje con imágenes o audio ya no recibe el grupo (FIN-269, decisión 4), y por eso
el recibo repetido se registra bien.

## Causa raíz

El modelo empareja el mensaje con los pendientes de la lista y lo lee como el estado que el usuario
quiere para ellos, no como gastos nuevos. Lo que lo muestra:

| Grupo recordado | Mensaje | Resultado |
|---|---|---|
| Los mismos tres gastos, sin cuotas (FIN-272) | El mismo registro | `CREATE_TRANSACTION`, 20 de 20 |
| Almuerzo y zapatos en la Mastercard **a 3 cuotas** | El mismo registro, sin cuotas | «Dime qué cambiar…», 18 de 18 (`VALIDATED` y `AUTO`) |
| Almuerzo y zapatos con **el 2 corregido a 5.000** | El mismo registro | «Corregí el movimiento 2.», el 2 vuelve a 300.000 |
| Otros gastos | El mismo registro | `CREATE_TRANSACTION`, 7 de 8 |

Cuando el mensaje coincide en todo con la lista, no hay nada que «ajustar» y el modelo registra. Cuando
difiere en un dato, el modelo trata el mensaje como la versión correcta de esos movimientos y llama
`corregir_movimiento`: si el dato es el monto, lo devuelve (300.000); si son las cuotas, no puede
mandarlas porque la regla 14 de `instrucciones.txt` prohíbe enviar cuotas que el usuario no menciona, y
la llamada sale con datos iguales a los guardados o sin datos. El back quita lo igual y responde «Dime
qué cambiar…». La viñeta «Un movimiento nuevo o una consulta se atienden como siempre…» de
`grupo-recordado.txt` no lo evita: para el modelo, el mensaje no es un movimiento nuevo sino uno de la
lista.

## Goals / Non-Goals

**Goals:** que el registro repetido sobre un grupo que difiere en las cuotas, o en cualquier dato que
deje la corrección sin cambios, registre siempre, sin depender de que el modelo obedezca una regla.

**Non-Goals:** el caso en que la corrección sí cambia un dato (el 2 devuelto a 300.000): ver
`proposal.md`, *Fuera de alcance*.

## Decisions

### 1. Reinterpretar el mensaje sin el grupo cuando la corrección no cambia nada

Si la decisión del modelo es actuar sobre el grupo y termina en `asistente.correccion.sin-cambios`, el
caso de uso llama otra vez a `AssistantModelPort.interpretar` con el mismo mensaje y el mismo contexto
pero sin el grupo (lista vacía, como para una foto). Sin grupo el adapter no agrega la sección ni declara
las funciones del grupo, así que el modelo solo puede registrar o consultar: es el camino de un alta sin
grupo, que es el que funciona.

Alternativas descartadas:

- **Una regla en `grupo-recordado.txt`** («un mensaje que describe gastos con su monto es siempre un alta,
  aunque coincida con la lista»). FIN-269 probó una viñeta equivalente para el recibo repetido y dio 0 de
  9; se resolvió fuera del prompt. Una regla de texto es una probabilidad; el criterio pide 10 de 10.
- **Un campo obligatorio en `corregir_movimiento` con las palabras del pedido** y verificar en el back que
  aparezcan en el mensaje. El modelo puede citar «300 mil» del propio registro y la verificación pasa;
  además cambia la declaración que usan todas las correcciones.
- **Convertir en el back la corrección sin cambios en un alta** con los datos del pendiente. La llamada
  no trae los datos del gasto (a veces no trae ninguno) y no dice cuántos gastos describe el mensaje.
- **Interpretar siempre dos veces** (con y sin grupo) y elegir. Duplica el costo y la latencia de todo
  mensaje con grupo para corregir un caso.

### 2. De la segunda respuesta solo se adopta un alta

Si la segunda interpretación es `CrearMovimientos`, se atiende como cualquier alta (`crear`), con sus
aclaraciones y su todo-o-nada. Si es cualquier otra cosa (sin función, una consulta), la respuesta es la
aclaración «Dime qué cambiar…» de la primera, como hoy: el mensaje se leyó primero como una corrección
sobre el grupo, y una corrección que repite un dato («el 1 en Salud» con el 1 ya en Salud) tiene que
seguir respondiendo eso, no `UNSUPPORTED`.

Una falla del modelo en la segunda llamada (502 `EXTERNAL_SERVICE_ERROR`) sale como cualquier falla del
modelo: no se escribió nada y el grupo no se toca.

### 3. El disparador es exactamente la aclaración sin cambios

Solo `asistente.correccion.sin-cambios` dispara la segunda llamada. Las demás aclaraciones de una
corrección (categoría inexistente, número no pendiente, cuotas fuera de rango, sin número) son
correcciones reales que no se pudieron aplicar y responden como hoy, con una sola llamada. La aclaración
sin cambios se lanza antes de `cambios.apply`, así que en ese punto no hay nada escrito que deshacer.

### 4. Lo que se recuerda sigue a la decisión atendida

`recordar` recibe la decisión que produjo la respuesta: con el alta, guarda el grupo nuevo (o la
conversación, si el alta pidió aclarar) como cualquier alta; con la aclaración sin cambios, la decisión
original, que renueva el plazo del grupo como hoy (*Una corrección sin cambios con grupo renueva el
plazo*). El grupo anterior no se modifica en ningún caso: sus pendientes siguen en la base.

### 5. El stub responde distinto con grupo y sin grupo

`StubAssistantAdapter` acepta una línea `--- sin grupo ---`: lo de antes es la respuesta cuando el
contexto trae grupo y lo de después, cuando no. Sin esa línea responde lo mismo en los dos casos, como
hoy. Así `bruno/` ejerce las dos ramas (alta y aclaración) sin Gemini.

### Casos borde de transición

No aplica: el change no agrega ni cambia una transición de estado. El alta usa el camino de `crear` sin
cambios y el grupo anterior no se escribe.

## Risks / Trade-offs

- [Una corrección real que repite un dato paga una llamada más a Gemini] → solo en ese caso, que es
  raro; el resultado es el mismo de hoy.
- [Sin grupo, el modelo registra algo que no es un gasto («el 1 en Salud»)] → `crear_movimiento` exige
  `monto` y el modo `VALIDATED` lo hace cumplir; la verificación manual lo corre con el modelo real.
- [La segunda llamada choca con el 429 de Gemini] → 502 como cualquier falla, sin escrituras.
- [El caso del monto devuelto sigue abierto] → declarado fuera de alcance en `proposal.md`.
