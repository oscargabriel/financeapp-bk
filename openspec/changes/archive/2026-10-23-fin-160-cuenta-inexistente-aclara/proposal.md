# Proposal

Origen: FIN-160 (Error), del epic FIN-11 «Asistente y Telegram». Apareció en FIN-145, al verificar
contra Gemini real (`gemini-3.1-flash-lite`) el 20-10-2026 con `dev@financeapp.local`.

## Why

«Gaste 20mil en la sex Shop con visa gold» respondió `CREATE_TRANSACTION` con el gasto en
«Mastercard Oro». `dev@` no tiene ninguna cuenta «Visa Gold». La regla 3 de
`asistente/instrucciones.txt` pide mandar tal cual un nombre que no está en la lista, y la regla 5
dice que la cuenta nunca se deduce. Aun así, el modelo tradujo «gold» por «oro» y mandó el nombre de
otra cuenta del usuario. Como el back resuelve por nombre exacto normalizado (`ResolutorDeNombres`),
ese nombre se encontró y el movimiento quedó pendiente en una cuenta que el usuario no nombró. El
back no tenía cómo notarlo, porque solo recibe el nombre de la lista.

Con el usuario se eligió el 23-10-2026 corregirlo en las dos capas: una instrucción más precisa para
el modelo y un control en el back que no dependa de que el modelo la obedezca.

## What Changes

- `crear_movimiento` gana dos argumentos: `cuenta_dicha` (las palabras con que el usuario nombró la
  cuenta, copiadas tal cual) y, en una transferencia, `cuenta_destino_dicha`. `cuenta_dicha` va en
  `required`.
- El back ya no acepta una cuenta solo porque su nombre exista. Además exige que lo que dijo el
  usuario la nombre: que coincida con ella sin tildes ni mayúsculas, o que sus palabras estén
  contenidas en las del nombre, o al revés. Las palabras vacías (`la`, `mi`, `de`…) no cuentan, y
  esa cuenta tiene que ser la única del usuario que cumple.
  - Si no la nombra, responde `NEEDS_CLARIFICATION` con «No encontré la cuenta «…»» y la lista.
  - Si lo dicho nombra a varias, la misma aclaración de ambigüedad de hoy.
  - Si falta `cuenta_dicha`, «Falta la cuenta», aunque venga `cuenta`: eso hace cumplir en el back
    la regla 5 («la cuenta nunca se deduce»).
- Con `cuenta` vacía y `cuenta_dicha` presente, la aclaración nombra lo que dijo el usuario («No
  encontré la cuenta «visa gold»») en vez de «Falta la cuenta».
- El «Otros» que completa un recibo toma la `cuenta_dicha` de su primer producto, como ya toma la
  cuenta.
- La regla 3 de `instrucciones.txt` y la descripción de `cuenta` en `funciones.json` prohíben
  traducir o completar el nombre: una cuenta de la lista solo vale si es la que el usuario nombró.
- La conversación de una aclaración (FIN-136) guarda y devuelve al modelo los dos argumentos nuevos.
- **Deja atrás parte de la decisión 3 de FA-77 (08-10-2026)**, que permitía al modelo traducir una
  referencia genérica: «la tarjeta» por «Visa Bancolombia». Con este control, una referencia sin
  palabras en común con el nombre pide aclaración. Lo aceptó el usuario el 23-10-2026.

Decisiones del epic FIN-11 que aplica: la del 13-10-2026, «el asistente traduce el mensaje a lo que
espera el sistema (cuenta, categoría, monto, descripción) y lo devuelve para confirmar», que no
autoriza a cambiar la cuenta nombrada por otra. Y la del 17-10-2026 sobre la conversación de una
aclaración: la respuesta del usuario completa el mensaje anterior. No choca con ninguna.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `asistente`: requisito nuevo, *La cuenta que nombró el usuario*. *Lo que el asistente no puede
  resolver* sigue igual: el control nuevo se suma a la búsqueda por nombre exacto, no la reemplaza.

## Impact

- `ia/domain/model/AssistantDecision.java` (`CrearMovimiento` con `cuentaDicha` y
  `cuentaDestinoDicha`).
- `ia/application/usecase/ResolutorDeNombres.java` (método nuevo) y `AssistantUseCase.java`
  (`DelUsuario.cuenta`, `resolver`, el «Otros» del recibo).
- `ia/infrastructure/adapter/out/assistant/FuncionesDelAsistente.java` (leer y escribir los
  argumentos nuevos).
- `src/main/resources/asistente/instrucciones.txt` y `funciones.json`.
- `bruno/`: todo request que llama `crear_movimiento` o `completar` con una cuenta agrega
  `cuenta_dicha` (31 archivos), más un request nuevo para la cuenta que el usuario no nombró.
- `docs/api/asistente.md` (*A tener en cuenta*) y `docs/verificaciones-manuales.md` (sección
  nueva con Gemini real).
- Sin cambios de base de datos ni de endpoints.

## Fuera de alcance

- El filtro `cuenta` de `consultar_movimientos`: una consulta no escribe nada, y un filtro mal
  traducido se ve en la respuesta. Queda con la resolución por nombre exacto.
- Las categorías: siguen eligiéndose de la lista y la deducción de FIN-145 no cambia.
- Que el back elija una cuenta por coincidencia parcial cuando el modelo manda `cuenta` vacía: el
  back solo verifica la cuenta que eligió el modelo, nunca la elige él (FA-77, decisión 3).
- FIN-138 (con una sola cuenta activa no se pregunta): cuando se haga, tendrá que tratar
  `cuenta_dicha` vacía.
