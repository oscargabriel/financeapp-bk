# Design

## Context

`Plan` es un enum sin comportamiento (`FREE`, `PAID`). `ResolvePlanUseCase` decide qué plan tiene
el usuario; cada consumidor decide por su cuenta qué significa ese plan, con `== Plan.FREE` o
`== Plan.PAID`.

## Goals / Non-Goals

**Goals:**
- Una sola respuesta a «¿da acceso total?», en `Plan`, que obligue a contestarla al añadir un valor.

**Non-Goals:**
- Cambiar cómo se resuelve el plan efectivo (`ResolvePlanUseCase`) o qué devuelve el API.

## Decisions

**El acceso total es un parámetro del constructor del enum**: `FREE(false)`, `PAID(true)`, con un
campo `private final boolean accesoTotal` y `daAccesoTotal()` que lo devuelve. Al no haber
constructor sin argumentos, una constante nueva sin el booleano no compila, que es lo que pide el
criterio de la tarea.

Descartadas:
- **Método abstracto con un cuerpo por constante** (`FREE { boolean daAccesoTotal() { return false; } }`):
  también obliga al compilador, pero con tres líneas por valor para decir un booleano.
- **`switch` exhaustivo dentro de `daAccesoTotal()`**: el compilador solo exige exhaustividad en un
  `switch` expresión sin `default`, y nada impide que alguien agregue un `default` y el valor nuevo
  pase sin decidir.
- **Un método en `ResolvePlanPort`** (`accesoTotal(userId)`): devolvería solo el booleano y
  `UserUseCase` necesita el plan para `GET /api/users/me`; quedarían dos preguntas sobre el mismo
  dato.

El «no compila» no se prueba con JUnit: lo garantiza la forma del enum. `PlanTest` prueba la
respuesta de cada valor.

## Risks / Trade-offs

- Ninguno de comportamiento: con `FREE` y `PAID`, `!daAccesoTotal()` equivale a `== FREE` y
  `daAccesoTotal()` a `== PAID`. Lo confirman los tests existentes de los siete puntos, que no
  cambian.
