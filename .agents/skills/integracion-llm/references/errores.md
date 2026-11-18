# Errores del proveedor: taxonomía propia, timeout y reintentos

## La taxonomía

Cinco tipos. El criterio para separarlos es **qué puede hacer distinto el usuario**:

| Tipo | Cuándo | Qué hace el usuario | HTTP propio sugerido |
|---|---|---|---|
| `no-disponible` | 5xx del proveedor, 404 (modelo retirado), sin red, timeout, error inesperado | Intentar más tarde | 502 (504 si fue timeout) |
| `cuota` | 429 | Esperar | 429 |
| `rechazo` | 400 o 403 del proveedor: petición mal armada, archivo que no admite, clave sin permiso | Revisar lo que envió (o es un bug) | 400 / 403 |
| `bloqueado` | Respuesta 200 que el filtro de seguridad cortó (ver `proveedores.md`) | Reformular | 200 con un resultado propio, o 422 |
| `respuesta-invalida` | 200 pero el cuerpo no parsea, no tiene la forma esperada o no cumple el esquema | Intentar de nuevo | 502 |

- Cada tipo tiene **un código propio** (`IA_NO_DISPONIBLE`, `IA_CUOTA`...) y **un mensaje fijo**
  en el idioma de la app. Al cliente nunca llega el cuerpo ni el mensaje del proveedor.
- La taxonomía puede colapsar hacia afuera si la UX no distingue: un backend puede responder un
  solo `502` con un código de «servicio externo caído» para todo lo que no es bloqueo, y tratar el
  bloqueo como «no entendí» (la misma respuesta que un mensaje sin función). Se decide y se escribe;
  internamente el log sigue diciendo el tipo.
- **«Sin función» no es un error**: el modelo respondió bien y decidió que el mensaje no pide nada
  que la app sepa hacer. Es un resultado del dominio (`NO_SOPORTADO`) con su texto fijo.
- Un error que no se esperaba (una excepción en el propio código) termina en `no-disponible`, con
  un `catch` de último nivel: nunca una traza hacia el cliente ni hacia la consola de un servidor
  de desarrollo.

## Dónde se traduce

En el borde con el proveedor (el adaptador o el proxy), una sola vez. El puerto del dominio solo
conoce la excepción o el código propio: así cambiar de proveedor no toca el manejo de errores.

```
WebClientResponseException 429 ─┐
fetch → Response.status 429 ────┼─→ cuota ─→ { status: 429, code: 'IA_CUOTA' }
SDK RateLimitError ─────────────┘
```

Un rechazo local (ruta o método equivocados, cuerpo demasiado grande, JSON ilegible) no es una falla
del proveedor: se responde sin llamarlo y sin loguearlo como tal.

## El log de una falla

Una línea, nivel `warn`: el status del proveedor o el tipo de la excepción (`TimeoutException`,
`ConnectException`) y el tipo propio. Nada más (`privacidad-y-logs.md`).

```
Modelo respondió status=503 → no-disponible
Modelo falló: TimeoutException → no-disponible
```

## Timeout

Siempre, por configuración y medido (`modelo-y-costos.md`). Del lado del cliente de la app
(navegador, móvil) el timeout propio debe ser **mayor** que el del servidor, para que el usuario
reciba el `504` traducido y no un corte de red sin explicación.

## Reintentos

Por defecto, **ninguno**. Si se decide una política, se escribe con estas condiciones:

- Solo para `cuota` y `no-disponible` transitorio (429, 503, 529 de algunos proveedores), nunca para
  `rechazo`: una petición mal armada falla igual la segunda vez.
- Respetar `Retry-After` si viene, con backoff y jitter.
- Máximo uno o dos, y el total (intentos más esperas) por debajo del timeout que ve el usuario.
- Contar cada intento como costo: la petición se cobra aunque la respuesta no llegue a tiempo.
- La llamada al modelo no tiene efectos, pero lo que la app hace con la respuesta sí: el reintento
  va **antes** de ejecutar, nunca después.
- Si se usa un SDK, sus reintentos por defecto se apagan o se fijan a mano. En un stack reactivo,
  `retryWhen(Retry.backoff(...).filter(...))`, nunca `retry()` sin filtro.

## Tests mínimos

Uno por fila de la tabla: 500, 429, 400/403, timeout (servidor que tarda más que un timeout corto),
cuerpo ilegible, respuesta bloqueada. Y uno que afirme que la respuesta propia no contiene el
mensaje que mandó el proveedor.
