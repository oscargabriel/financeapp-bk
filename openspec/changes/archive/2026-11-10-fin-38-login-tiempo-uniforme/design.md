# Design

## Context

Ver `proposal.md`, *Why*. `AuthUseCase.login` hoy es
`findActiveByEmail(...).filter(hash != null && hasher.matches(...)).switchIfEmpty(error)`: el `&&`
y el `Mono` vacío saltan la verificación en cuatro de los cinco caminos de fallo.
`UserRepositoryPort.findActiveByEmail` no emite nada para un correo desconocido, inactivo o borrado, así
que esos tres son un solo camino para el caso de uso.

## Goals / Non-Goals

**Goals:**

- Una verificación de hash, y solo una, en cada intento de login que llega al caso de uso.
- Que el costo del señuelo sea el de un hash real, también si mañana cambia el costo o el algoritmo.

**Non-Goals:**

- Tiempo idéntico al milisegundo: quedan la consulta, que con o sin fila cuesta casi lo mismo, y la
  apertura de la sesión, que solo ocurre en el login correcto y ya se distingue por el 200.
- Cambiar de hilo la verificación (FIN-285).

## Decisions

### 1. El señuelo lo entrega el puerto, calculado al construir el adapter

`PasswordHasherPort` gana `decoyHash()`: un hash del mismo algoritmo y costo que los que produce
`hash`. `BCryptPasswordHasherAdapter` lo calcula una vez en su constructor, hasheando un valor aleatorio
que no guarda, y lo devuelve siempre igual. El constructor pasa a ser explícito: construye algo con la
dependencia, uno de los casos que `AGENTS.md` admite.

Descartado:

- **Una constante BCrypt en `AuthUseCase`.** El caso de uso conocería el algoritmo, que es lo que el
  puerto aísla, y `ArquitecturaTest` no lo impediría pero el comentario del puerto sí lo contradice.
- **Una constante en el adapter.** Lleva el costo escrito (`$2a$10$`): si el `PasswordEncoder` sube de
  costo, el señuelo queda más barato que un hash real y el oráculo vuelve sin que ningún test falle.
- **Un método `matchesNothing(clave)` que haga todo dentro del adapter.** Esconde en el adapter la regla
  de que el resultado se descarta, que es del caso de uso y es lo que su test tiene que ver.

Precio: un BCrypt más en el arranque, también en el entrenamiento del caché AOT. No toca la base ni la
red, y corre en el hilo que construye el contexto, no en uno de Reactor.

### 2. El resultado contra el señuelo se descarta en el caso de uso

El login tiene dos ramas y cada una verifica exactamente una vez. Con hash guardado, contra ese hash:
si coincide abre la sesión y si no, emite el error. Sin hash guardado —`findActiveByEmail` vacío o un
usuario sin contraseña—, contra el señuelo, y emite el mismo error sin mirar el resultado. La rama del
señuelo cuelga de un `switchIfEmpty` con `Mono.defer`: solo corre cuando no hubo hash, y como la
contraseña incorrecta sale como error y no como vacío, no la dispara. No puede ir en un
`defaultIfEmpty`, que evalúa su argumento siempre y pagaría dos BCrypt en el camino feliz.

Descartado tras la revisión de código: un `UserCredentials` centinela con id nulo que recorría la misma
cadena que un usuario real. Lo único que le impedía llegar a abrir una sesión era el filtro.

Así «el hash señuelo no corresponde a ninguna contraseña utilizable» no depende de que nadie conozca su
origen: aunque coincidiera, no abre sesión.

## Risks / Trade-offs

- [Un cambio futuro reordena la condición y vuelve a saltar la verificación] → los tests del caso de uso
  verifican la llamada al hasher con el señuelo en los dos caminos sin hash, y que el camino feliz la
  llama una sola vez.
- [El arranque en frío crece lo que cuesta un BCrypt] → aceptado; es una vez por instancia.
- [Un hash guardado con otro costo tarda distinto que el señuelo] → hoy todos los hashes salen del mismo
  `PasswordEncoder`. Si alguna vez sube el costo, los hashes viejos quedan más baratos que el señuelo
  hasta que se rehasheen: quien cambie el costo tiene que resolverlo ahí.
- [Cada intento con un correo desconocido cuesta ahora un BCrypt, en el hilo que entregó la fila] → es
  el precio de cerrar el oráculo. Lo acotan FIN-285, que saca la verificación del event loop, y FIN-291,
  que limita los intentos.
