# Design

## Context

`GeminiAssistantAdapter.interpretar` hace una sola llamada a `generateContent` con
`.timeout(asistente.gemini.timeout)`, y cualquier falla sale como 502 `EXTERNAL_SERVICE_ERROR`. El
default de `GEMINI_TIMEOUT` es 20 s en `application.yaml` y 30 s en el servicio desde FIN-134. El
perfil local usa `gemini-3.1-flash-lite` y el servicio `gemini-3.5-flash-lite` (FA-100).

## Mediciones (24-10-2026)

Con la app de la rama (`java -jar`, perfil `local`, puerto 8082) y `dev@financeapp.local`, el mismo
mensaje de FIN-145 («Gaste 20mil en la sex Shop con visa gold»). Se reinició la app entre ciclos,
para que el primer envío de cada uno fuera en frío. `GEMINI_TIMEOUT=120s`, para ver la latencia real
en vez del corte. Logs de `reactor.netty.http.client` y `reactor.netty.resources` en `DEBUG`, para
separar conexión y TLS, y `org.springframework.core.codec` en `TRACE`, para leer el `usageMetadata`
de la respuesta.

**El primer llamado de la app.** En el primer envío tras arrancar, desde que llega la petición:

| Tramo | Tiempo |
|---|---|
| La app hasta mandar la petición a Gemini (primer JWT, primeras consultas R2DBC del contexto) | 0,9 s |
| Crear el pool de Reactor Netty | 0,55 s |
| TCP hasta `generativelanguage.googleapis.com` | 0,3 s |
| TLS | 0,5 s |
| **Sobrecosto en frío** | **≈ 2,3 s** |
| Lo mismo con la app caliente (la conexión se reutiliza) | ≈ 0,07 s |

**El mensaje en frío y en caliente.** Respuestas de Gemini sin `thoughtsTokenCount`, o sea sin
razonamiento; entre 2.220 y 2.480 tokens de entrada y entre 60 y 70 de salida. El tamaño no cambia
entre envíos:

| Modelo | Envíos | 503 | Más de 20 s | Rango de los 200 | Primer envío de cada ciclo |
|---|---|---|---|---|---|
| `gemini-3.1-flash-lite`, texto | 41 en 7 ciclos | 14, a los 1,0–19,6 s | 4: 33,1, 37,9, 39,1 y 39,4 s | 0,8–39,4 s | 4,2, 33,1, 503, 3,2, 4,5, 4,2 y 39,4 s |
| `gemini-3.5-flash-lite`, texto | 18 en 3 ciclos | 0 | 0 | 0,76–4,8 s | 4,2, 4,8 y 3,8 s |
| `gemini-3.5-flash-lite`, una imagen con «con la Nequi» (`recibo-1`, `recibo-super` de FIN-137) | 12 en 2 ciclos | 0 | 0 | 3,2–10,5 s | 9,2 y 10,5 s |

Entre las 08:07 y las 08:10 se alternaron 3.1, 3.5 y 3.1 en la misma ventana. 3.1 dio 4 errores 503
y dos envíos de 39 s; 3.5 respondió 6 de 6 en menos de 4 s. Una primera corrida con el timeout de
20 s repitió el síntoma de la tarea al revés: el primer envío en frío tardó 4,0 s y el segundo, en
caliente, agotó los 20 s.

**Conclusión.** La causa es la capacidad de `gemini-3.1-flash-lite`: errores 503 y colas largas en
cualquier envío, frío o caliente. El primer llamado de la app suma unos 2,3 s y no explica un corte
a los 20 s. Con `gemini-3.5-flash-lite` no se reprodujo. Un 503 o una cola larga pueden darse también
con el modelo del servicio: FIN-113 vio un 503 con varios archivos, aunque fue con 3.1.

## Goals / Non-Goals

**Goals:**
- Que un 503 o un intento colgado de Gemini no lleguen al usuario si un segundo intento responde
  dentro del tope total de hoy.
- El local con el mismo modelo y los mismos tiempos que el servicio.

**Non-Goals:**
- Bajar los 2,3 s del arranque en frío.
- Reintentos en los otros clientes HTTP (Telegram, tasas, Google).

## Decisions

### Un reintento con tope por intento, dentro del tope total

`interpretar` arma el cuerpo **una vez** y lo manda en un intento con `.timeout(intento)`. Un
`retryWhen(Retry.fixedDelay(1, 500 ms).filter(reintentable))` lo repite una vez. Por fuera,
`.timeout(timeout)` corta toda la llamada, reintento incluido, y recién después va
`.map(this::decision)`. `onRetryExhaustedThrow` devuelve la falla original, no el
`RetryExhaustedException`, para que `noDisponible` siga logueando el status o el tipo real.

Alternativas descartadas:

- **Solo subir `GEMINI_TIMEOUT`.** Con 3.1 cubre las colas de 33–39 s a cambio de un usuario
  esperando 40 s, y no arregla los 503, que eran 14 de 18 fallas.
- **Pedido de respaldo en paralelo** (lanzar un segundo pedido a los N s sin cancelar el primero y
  quedarse con el que llegue antes). No corta un pedido lento pero legítimo, como uno con varios
  archivos. Es más código reactivo (`firstWithValue`, un `cache` que no cancela al perdedor) para un
  caso que con 3.5 no se midió. El usuario eligió el reintento (24-10-2026).
- **Varios reintentos con backoff exponencial.** No caben en el tope total: con 30 s y 15 s por
  intento entra exactamente uno.

### Qué se reintenta

Sí: `TimeoutException` del tope por intento, `WebClientResponseException` 5xx (500, 502, 503 y 504)
y `WebClientRequestException` (conexión rechazada o cerrada antes de la respuesta). No: un 4xx
(clave inválida, cuerpo rechazado, 429 de cuota), que daría lo mismo, ni un cuerpo que no se puede
interpretar, que se decide en `decision` después del reintento. La `TimeoutException` del tope
total queda por fuera de `retryWhen` y no se reintenta.

La llamada es segura de repetir: `generateContent` no tiene efectos, y nada se crea hasta que
`interpretar` devuelve.

### Los topes: 30 s en total y 15 s por intento

`GEMINI_TIMEOUT` conserva su significado de tope total, para que el peor caso que ven el front y el
bot no cambie. Su default pasa de 20 s a 30 s, el valor del servicio: con 20 s, a un reintento tras
un intento de 15 s le quedarían 4,5 s. La variable del servicio se mantiene definida con el mismo
valor; no hace falta tocarla.

`GEMINI_TIMEOUT_INTENTO` (`asistente.gemini.timeout-intento`) vale 15 s: un 40 % por encima del peor
envío medido con 3.5 (10,5 s, una imagen en frío). Así, la mitad del tope total queda para el
reintento. Ninguno de los dos se valida al arrancar: un valor absurdo hace fallar al asistente, no
la app, y se corrige por variable.

### La espera entre intentos: 500 ms fijos

Un 503 de sobrecarga se repite si el reintento sale de inmediato. Medio segundo apenas pesa frente al
tope total. No es exponencial porque hay un solo reintento.

### El log del reintento

Cada intento fallido que se reintenta deja un `WARN` con el mismo formato que la falla final:
`Gemini respondio status=503, se reintenta` o `Gemini fallo: TimeoutException, se reintenta`. Nunca
la clave, el prompt, el texto ni el cuerpo, como exige *Falla del modelo*. El motivo sale de un
método `motivo(Throwable)` que comparten el log del reintento y `noDisponible`.

### El local pasa a `gemini-3.5-flash-lite`

Decisión del usuario del 24-10-2026. Revierte la parte de FA-100 que dejaba el local en
`gemini-3.1-flash-lite`: las verificaciones contra Gemini real se hacían con un modelo distinto al del
servicio y mucho menos estable. El modelo vive en `application-local.yaml` y `application-prod.yaml`,
que no se versionan. Por eso el cambio se hace en la máquina, y lo registran el bloque de `AGENTS.md`
y la fila de `GEMINI_MODEL` en `docs/despliegue.md`. Las corridas viejas de
`docs/verificaciones-manuales.md` se quedan como están, con el modelo que usaron.

### El Gemini falso del test atiende en paralelo y por guion

El `HttpServer` de `GeminiAssistantAdapterTest` atiende con el hilo del despachador. Un intento
cortado que sigue durmiendo bloquearía el reintento. Pasa a `setExecutor(Executors.newCachedThreadPool())`
y gana una cola de respuestas por petición (status, demora y cuerpo). Cuando la cola se vacía, usa
los campos `status`, `respuesta` y `demoraMs` de hoy, así que los tests existentes no cambian.
`peticiones` ya cuenta las llamadas.

## Risks / Trade-offs

- [Un mensaje legítimo de más de 15 s, como tres imágenes y un audio, se corta y se repite] → El
  reintento suele volver más rápido. Si no, el 502 llega a los 30 s, como hoy. Si las corridas con
  varios archivos lo muestran seguido, se sube `GEMINI_TIMEOUT_INTENTO` en el servicio, sin
  desplegar.
- [Doble costo de tokens en los mensajes reintentados] → Un intento de texto son unos 2.500 tokens
  de entrada. Solo se paga en las fallas, que con 3.5 no se midieron.
- [Un intento cortado puede haberse procesado igual en Google] → No tiene efectos; solo se pagan sus
  tokens.
- [Con 3.1, el reintento no salva todos los casos: dos 503 seguidos se vieron (08:04:45–46)] → Por
  eso el local pasa a 3.5.

## Migration Plan

Sin migración de datos. Al desplegar, el servicio sigue con `GEMINI_TIMEOUT=30s` y toma el default de
15 s por intento. Para volver atrás basta con revertir el commit en `main`, o definir
`GEMINI_TIMEOUT_INTENTO=30s` en el servicio, que en la práctica desactiva el reintento por lentitud.
