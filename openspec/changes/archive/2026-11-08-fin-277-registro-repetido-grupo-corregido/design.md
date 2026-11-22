# Design

## Context

Desde FIN-274, `AssistantUseCase.atender` llama al modelo con el grupo recordado. Si la decisión es
`ActuarSobreElGrupo`, solo trae correcciones y estas no cambian nada (`Atendida.reinterpretable`), vuelve
a llamar sin el grupo y adopta un alta. Cuando la corrección sí cambia un dato, `atendida` → `actuar`
la aplica y escribe: no hay un punto donde mirar la decisión antes de la escritura.

`recordar` guarda la conversación de un alta que pidió aclaración y **borra el grupo**
(`AssistantUseCase.java`, `recordar`, rama `CrearMovimientos` con `NEEDS_CLARIFICATION`).
`GeminiAssistantAdapter.instruccion` ya sabe armar la instrucción con las dos secciones a la vez:
aclaración (`aclaracion-pendiente.txt`, reglas 13 y 14) y grupo (`grupo-recordado.txt`). Hasta hoy no
coincidían nunca, porque la aclaración de un alta olvidaba el grupo.

Las llamadas del modelo no salen en el log: `decision` arma la `AssistantDecision` y lo guardado no se
loguea (*Lo que recibe el modelo con una conversación*). Por eso no sabemos qué argumentos manda Gemini
en el registro repetido sobre un grupo corregido. El `probador` de FIN-272 solo vio la respuesta,
«Corregí el movimiento 2.».

## Goals / Non-Goals

**Goals:** que un registro repetido que el modelo lee como corrección no corrija en silencio: que el
asistente pregunte si se registra de nuevo, y que «sí» registre y «el 2 por …» corrija.

**Non-Goals:** botones para la pregunta; cambiar el prompt.

## Decisions

### 1. Preguntar, decidido por el usuario

El usuario eligió preguntar (08-11-2026).

Alternativas descartadas:

- **Registrar como alta** cuando sin el grupo el modelo registra. Descartada porque una corrección real
  que nombra los gastos («el almuerzo por 25 mil y los zapatos por 280 mil») pasaría a ser un alta sin
  aviso.
- **Dejarlo como está** y documentar que hay que decir «registra otra vez». Descartada porque el criterio
  del issue pide que el registro repetido no deshaga la corrección.

### 2. La señal: la segunda lectura registra los mismos gastos del grupo

Con un grupo recordado, si la decisión es una `ActuarSobreElGrupo` con alguna corrección que cambia un
dato, **con o sin confirmaciones y descartes**, se llama al modelo otra vez, sin el grupo y sin la
aclaración pendiente, antes de `actuar` y sin escribir nada. Se pregunta solo si esa segunda lectura
registra y **cada gasto que registra coincide por descripción con un pendiente del grupo**: la
descripción normalizada (minúsculas, sin tildes, espacios colapsados) es igual a la de alguno. Un gasto
sin descripción no coincide. En cualquier otro caso, incluida una falla del modelo en la segunda lectura,
la decisión original se atiende como hoy. Decidido por el usuario el 08-11-2026, en dos pasos: el punto
de control y la primera verificación manual.

La segunda lectura va sin la aclaración pendiente porque el grupo y la aclaración solo conviven tras la
pregunta: con ella, la regla 13 completaba el alta guardada con «el 2 por 300.000» y la pregunta volvía
en bucle.

La primera señal, una hipótesis, era «correcciones que nombran cada pendiente con `descripcion` y
`monto`». El grupo 1 la midió contra Gemini (`gemini-3.5-flash-lite`, 5 corridas por caso) con el log
`DEBUG` de `GeminiAssistantAdapter.decision`, que registra por llamada el nombre de la función, las
claves de sus argumentos y el valor de `numero`, nunca montos, descripciones ni cuentas:

| Caso | Lo que llamó el modelo | Señal |
|---|---|---|
| (a) Registro repetido sobre el grupo con el 2 en 5.000 | a1: solo el 2 `[cuenta, monto, cuenta_dicha]`. a2: el 1 `[cuenta, cuenta_dicha]` y el 2 `[monto, cuenta, cuenta_dicha]`. a3: lo de a2 más `confirmar_movimientos`, y los dos quedaron `CONFIRMED`. a4 y a5: dos `crear_movimiento` (camino de FIN-274) | 0 de 5 |
| (b) «el 2 por 300.000» | 5/5: solo el 2 `[monto]` | 0 de 5 |
| (c) «el almuerzo por 25 mil y los zapatos por 280 mil» | 5/5: el 1 y el 2 `[monto]` | 0 de 5 |

`descripcion` no apareció en ninguna de las 15 corridas. Ante el mismo mensaje, el modelo corrige una
parte, corrige todo o además confirma: ninguna forma de la llamada separa el registro repetido de una
corrección real.

La segunda señal fue «toda corrección que cambia algo y que sin el grupo se lee como alta». La primera
verificación manual (08-11-2026) la tumbó: sin el grupo, Gemini lee «el 2 por 5.000» como un gasto
nuevo (`crear_movimiento` con `descripcion` y `monto`), así que toda corrección de monto preguntaba (0 de
10 corrigieron), y la respuesta «el 2 por 300.000» a la pregunta volvía a preguntar (0 de 3). «El 1 en
Salud», «a 3 cuotas» y la fecha sí corrigieron, y el registro repetido con «sí, regístralos» no tocó el
grupo anterior en 10 de 10. Lo que separa los dos casos es **qué** registra la segunda lectura: el
registro repetido vuelve a nombrar «almuerzo» y «zapatos», y la corrección no nombra ningún gasto del
grupo.

El log se queda: es la única forma de diagnosticar qué llamó el modelo sin exponer datos, y el perfil
`prod` no activa `DEBUG`. `numero` lo escribe el modelo, así que solo sale si son de 1 a 3 dígitos; si
no, sale `numero=?`, para que no se cuele texto del usuario ni un salto de línea.

Alternativas descartadas:

- **Correcciones que nombran cada pendiente con descripción y monto**: 0 de 15 contra Gemini.
- **Preguntar siempre que la segunda lectura registre**: toda corrección de monto preguntaba.
- **Reinterpretar solo cuando hay una corrección por cada pendiente**: ahorra la llamada en «el 2 por …»,
  pero el registro repetido que el modelo lee como «solo el 2» (a1) seguiría corrigiendo en silencio.
- **Comparar con los valores del registro original** (la corrección «devuelve» el 2 a lo registrado).
  «El 2 por 300.000» después de «el 2 por 5.000» hace lo mismo, y además habría que guardar los valores
  originales.
- **Una huella del texto del registro** en `assistant_pending_groups`. Pide un `update/` del esquema,
  rompe la regla de esa tabla de no guardar nada del texto del usuario y no reconoce el registro dicho con
  otras palabras.
- **Cambiar `grupo-recordado.txt`** para que un gasto completo se lea como alta. El modelo ya mostró tres
  conductas con el mismo mensaje: otra regla en el prompt no da una garantía que se pueda probar.

### 3. Solo pregunta si la segunda interpretación registra

La segunda llamada es propia de esta regla: el contexto de FIN-274 sin el grupo y, además, sin la
aclaración pendiente. Si devuelve `CrearMovimientos` que coincide con el grupo (decisión 2), se pregunta y
no se escribe nada de la decisión original, tampoco sus confirmaciones ni sus descartes. Si devuelve otra
cosa, un alta que no coincide o una falla, la decisión original se atiende como hoy: correcciones,
confirmaciones y descartes. La falla no sale como 502: la segunda lectura solo verifica, y una corrección
válida no se pierde por ella.

Para saber si la decisión cambia algo sin escribir, se reusa `resolver(CorregirMovimiento, …)`, que
quita lo igual y no escribe. Si `actuar` respondería la aclaración sin cambios para la decisión (alguna
corrección queda vacía), cuenta como «no cambia» y decide el camino de FIN-274 (`reinterpretable`), que
registra sin preguntar: ahí no hay ninguna corrección que perder. Así una decisión no llega a la tercera
llamada. Otra aclaración o un rechazo se propagan como hoy, con una sola llamada. Una decisión con solo
confirmaciones o descartes no se reinterpreta.

### 4. La pregunta es la aclaración de un alta que no olvida el grupo

La respuesta es `NEEDS_CLARIFICATION` con la clave nueva `asistente.repetido.pregunta`, que lleva como
argumento la cantidad de gastos y concuerda en número con ella (`choice`: «Ese gasto se parece…» /
«Esos 2 gastos se parecen…»). No afirma que ya estén registrados: dice que se parecen al último
registro, pregunta si los registra otra vez como nuevos y ofrece corregir con el número y el dato, como
«el 1 por 20.000». En inglés, su equivalente. `recordar` guarda la conversación con los movimientos de la
segunda interpretación y ese `message`, como cualquier aclaración de alta, pero **renueva el grupo en vez
de borrarlo**. `Atendida` lleva una marca para esa rama.

A la respuesta la atiende lo que ya existe. La instrucción lleva las dos secciones, aclaración y grupo.
Con «sí, regístralos», la regla 13 de `aclaracion-pendiente.txt` vuelve a llamar `crear_movimiento`, y
el alta registra un grupo nuevo y reemplaza al recordado. Con «el 2 por 300.000», la regla 14 lo atiende
como mensaje nuevo: `corregir_movimiento` sobre el grupo, y `recordar` borra la conversación.

**Una confirmación en respuesta a la pregunta es un «sí».** Con `gemini-3.1-flash-lite`, «sí,
regístralos» salió como `confirmar_movimientos` en 7 de 7, y confirmó el grupo anterior (verificación
manual del 08-11-2026; con `gemini-3.5-flash-lite` había registrado en 8 de 8). Decidido por el usuario
el mismo día: con una aclaración pendiente **y** un grupo recordado, estado al que solo se llega tras
esta pregunta, una `ActuarSobreElGrupo` con solo confirmaciones se atiende como el alta de los gastos de
la aclaración: registra un grupo nuevo y no confirma nada. Si el usuario de verdad quería confirmar, el
error es un duplicado pendiente que se descarta, que es más barato de deshacer que un movimiento
confirmado. Las correcciones y los descartes siguen su camino.

Alternativa descartada: **una regla en `aclaracion-pendiente.txt`** para que «sí» sea `crear_movimiento`.
El mismo mensaje cambió de lectura entre dos modelos, y otra regla no da una garantía que se pueda
probar.

Alternativas descartadas:

- **Un estado propio para la pregunta**, una tabla o un campo con «alta propuesta + correcciones
  propuestas», y una respuesta por palabra clave sin modelo. Es otro mecanismo de memoria para el mismo
  ciclo de vida que ya tiene la conversación, y rompe la regla de que todo mensaje lo interpreta el
  modelo.
- **Guardar la conversación y olvidar el grupo**, como cualquier aclaración. «El 2 por 300.000» dejaría
  de tener grupo sobre el que corregir.

### 5. Prompt y stub sin cambios

Las reglas 13 y 14 ya cubren las dos respuestas. El stub de FIN-274 (`--- sin grupo ---`) basta para que
`bruno/` ejerza la pregunta: con grupo, una `corregir_movimiento` que cambia el 2; sin grupo, dos
`crear_movimiento` con las descripciones del grupo. Con una descripción que no está en el grupo, el mismo
stub ejerce la corrección que se aplica. Los requests de corrección que ya existen no llevan esa línea, así que el stub
responde lo mismo sin el grupo, una corrección que no registra, y siguen corrigiendo con una llamada más.

### Casos borde de transición

No aplica: no se agrega ni cambia una transición de estado de un movimiento. La pregunta no escribe nada.
La respuesta «sí» usa el alta de siempre y «el 2 por …» la corrección de siempre.

## Risks / Trade-offs

- [Con la aclaración y el grupo a la vez, «sí, regístralos» se lee como otra cosa] → pasó con
  `gemini-3.1-flash-lite`, que confirmaba. La confirmación se toma como «sí» (decisión 4). Otra lectura
  (una corrección, un descarte) sigue su camino.
- [Una corrección real que nombra los gastos pregunta de más] → se acepta (decisión 1); el usuario
  responde con el número y el dato. Pasa con «el almuerzo por 25 mil y los zapatos por 280 mil», que la
  verificación manual solo anota. «El 2 por 300.000», «el 1 en Salud» y «a 3 cuotas» tienen que corregir
  sin pregunta en 10 de 10: si no, el change para y se decide en `/opsx:update`.
- [El registro repetido con otras palabras («almuerzo» por «el almuerzo de hoy»)] → no coincide y corrige
  como antes de FIN-277. Se acepta: la comparación es exacta tras normalizar, sin heurísticas de
  parecido.
- [El registro repetido todavía corrige en silencio a veces] → con `gemini-3.1-flash-lite`, 1 de 13
  corridas (antes de FIN-277, con 3.5, 3 de 5): la segunda lectura no dio los mismos gastos. El usuario lo
  aceptó al entregar (08-11-2026); reducirlo pide otra señal.
- [Una llamada más a Gemini] → en cada corrección que cambia algo. El usuario la aceptó (08-11-2026). En
  la primera verificación manual, la cuota de la clave (429) se agotó a mitad de la corrida.
