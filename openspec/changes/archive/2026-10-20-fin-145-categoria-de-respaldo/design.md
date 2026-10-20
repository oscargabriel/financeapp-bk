# Design

## Context

`AssistantUseCase.resolver` resuelve la categoría con `DelUsuario.categoriaPara(tipo, nombre)`, que
filtra las categorías vivas por tipo y, con el nombre vacío, lanza la `Aclaracion` «Falta la
categoria. Tus categorias de gasto: …». Las categorías llegan una vez por mensaje desde
`NamesQueryPort.findLiveCategories`, que hoy lee `id`, `name` y `applies_to`.

FIN-144 dejó en `finance.categories` la columna `is_fallback`, con un índice único parcial por
`(user_id, applies_to)` entre las vivas, un `CHECK` que impide borrarlas, y el registro y el update
que se las dan a todo usuario: una de tipo `EXPENSE` y una de tipo `INCOME`, ninguna `BOTH`.

## Goals / Non-Goals

**Goals:**

- Que el caso de uso, no el modelo, garantice que un gasto o un ingreso sin categoría se registra.
- Que la instrucción deje de pedir omitir la categoría cuando caben varias.

**Non-Goals:**

- Cambiar las consultas, el contrato JSON o el esquema.

## Decisions

### La de respaldo se reconoce por `is_fallback`

`UserCategory` gana el componente `fallback` y `AsistenteNombresR2dbcAdapter` lo lee en la misma
consulta de `CATEGORIAS`. `categoriaPara` busca, para un nombre vacío, la viva con `fallback` y el
mismo `appliesTo` que el tipo (`EXPENSE` o `INCOME`, sin `compatibles()`: la de respaldo nunca es
`BOTH`).

- *Por el nombre «Otros gastos»*: descartado por la misma razón que en FIN-144: ata la regla a un
  texto repetido en Java, SQL y la instrucción.
- *Una consulta propia (`findFallbackCategory`)*: descartado. Las categorías ya llegan enteras en
  cada mensaje; otra consulta sería un viaje más a la base para un dato que ya está.

### El caso de uso completa la categoría, la instrucción solo deja de pedir la aclaración

La instrucción dice que, si no encaja ninguna, no la envíe: el sistema la registra en la de
respaldo. El caso de uso hace la sustitución.

- *Pedirle al modelo que mande «Otros gastos»*: descartado como garantía. Depende de que el modelo
  obedezca, y el stub de Bruno, una llamada vieja guardada en la conversación de FIN-136 o un modelo
  que omita el argumento seguirían cayendo en la aclaración. Si el modelo la nombra igual, se
  resuelve por nombre y el resultado es el mismo.

### Un producto sin categoría toma la del recibo antes que la de respaldo

En `resolver`, si `categoria` viene vacía se usa `categoriaRecibo`, y si también viene vacía, la de
respaldo. Así se cumple la decisión del epic del 17-10-2026 («si no encaja ninguna, la del recibo»)
aunque el modelo solo mande `categoria_recibo`. Una `categoria_recibo` que no existe sigue pidiendo
aclaración, como una `categoria` que no existe.

- *Ir directo a la de respaldo*: descartado. Perdería una categoría que el modelo sí dedujo, y el
  criterio del issue solo manda a «Otros gastos» el producto sin ninguna de las dos.

El «Otros» de la diferencia no cambia de código: `otros(...)` ya toma la primera `categoria_recibo`
o la `categoria` de la primera llamada, y si las dos son nulas el «Otros» llega sin categoría y cae
en la de respaldo al resolverse.

### Sin la de respaldo, la aclaración de hoy

Si el usuario no tuviera la de respaldo de ese tipo, `categoriaPara` responde la `Aclaracion`
«Falta la categoria» con la lista, como hoy, en vez de un 500. FIN-144 lo hace imposible en datos
cargados por el registro, el update o los scripts de `docs/database/`; la rama queda porque el
`Optional` vacío tiene que ir a algún lado, y su test es el mismo de hoy con un usuario sin las de
respaldo.

### Bruno: el gasto sin categoría pasa al final de la carpeta

`gasto-sin-categoria.yml` (seq 19) registraba nada; ahora deja un grupo pendiente, y
`pendientes-sin-las-aclaraciones.yml` (seq 21) cuenta exactamente 2 pendientes. Se mueve al final de
`bruno/assistant/` y lo sigue un request que descarta su grupo, para no tocar los conteos de las
demás. Un solo mensaje cubre gasto, ingreso y un recibo de dos productos sin categorías con
faltante para el total: cinco movimientos en un grupo, un solo descarte.

- *Dejarlo en su lugar y subir los conteos posteriores*: descartado. Toca cinco requests ajenos a la
  tarea por un pendiente que no les importa.

### La verificación con Gemini real usa la cuenta Nequi de `dev@`

`dev@financeapp.local` no tiene «Visa Gold». Se manda el mensaje exacto del issue, que tiene que
responder la aclaración de la cuenta y no la de la categoría, y después «de nequi», que la completa
con FIN-136 y registra el gasto. Se agrega un ingreso sin categoría clara. Lo esperado admite «Otros
gastos» o la categoría que el modelo juzgue más probable (decisión del 18-10-2026): lo que no se
admite es pedir la categoría.

## Risks / Trade-offs

- [El modelo, con la regla nueva, elige una categoría poco acertada en vez de omitirla] → Aceptado
  por la decisión del epic; el movimiento queda pendiente y el usuario lo corrige al aprobarlo. La
  corrida manual deja anotado qué eligió.
- [Un usuario podría no notar que algo cayó en «Otros gastos»] → El `message` nombra la categoría de
  cada movimiento, como hoy.
