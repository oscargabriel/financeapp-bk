# Design

## Context

Ver `proposal.md` (*Why*). FIN-291 creó `IntentosDeLogin` (componente en `core/application/usecase`),
`IntentosDeLoginProperties` (`@ConfigurationProperties("login.intentos")`), el flujo de reserva en
`AuthUseCase.login` y el 429 `TOO_MANY_REQUESTS` con `Retry-After`. El contrato de FIN-306 ya viene
decidido en el issue: mismo 429 sin distinguir cuál límite se superó, configuración propia para el
máximo y la ventana por IP, y sin borrar el conteo de la IP al acertar.

## Goals / Non-Goals

**Goals:**
- Frenar ráfagas de fallos con correos distintos desde una misma IP antes de ejecutar BCrypt y antes
  de desalojar entradas vigentes del mapa de pares.
- Mantener la protección contra carreras concurrentes (reservar antes de verificar) sin penalizar
  logins legítimos detrás de una misma IP.
- Mantener acotada la memoria tanto para pares como para IPs.

**Non-Goals:**
- Cambiar el 429, `WebExceptionHandler`, `AuthController` o la forma de extraer la IP de
  `X-Forwarded-For`.
- Compartir el conteo entre instancias o persistirlo en base de datos.

## Decisions

### 1. Dos conteos acotados dentro de `IntentosDeLogin` con una clase interna `ConteoAcotado`

`IntentosDeLogin` mantiene dos instancias de una clase privada `ConteoAcotado`:
- `pares`: clave SHA-256 de `correo normalizado + separador + ip`, límite `(maxFallos, ventana, maxEntradas)`.
- `ips`: clave SHA-256 de `ip`, límite `(maxFallosIp, ventanaIp, maxEntradas)`.

Ambas comparten exactamente la misma lógica de ventana deslizante, bloqueo hasta `último + ventana`,
devolución de una ocurrencia específica y descarte en el tope (primero vencidas, luego la más
antigua). Hashear también la IP garantiza tamaño fijo por entrada aunque `X-Forwarded-For` traiga una
cadena larga.

Descartado: crear un segundo bean (`IntentosPorIp`) y coordinar ambos desde `AuthUseCase`. Repartiría
la atomicidad de reserva, reversión y acierto entre dos clases y obligaría a `AuthUseCase` a conocer
dos contadores cuando para el caso de uso sigue siendo una sola decisión de admisión.

### 2. Orden de comprobación y rollback en `reservar`

Al llamar a `reservar(correo, ip)` con un único instante `ahora = clock.instant()`:
1. Comprobación de solo lectura `ips.esperaActual(claveIp, ahora)`: si la IP ya está bloqueada, no se
   escribe en `pares` ni en `ips` y se devuelve el máximo entre esa espera y
   `pares.esperaActual(clavePar, ahora)`. Así una IP ya bloqueada no puede insertar correos distintos
   en `pares` ni desalojar pares legítimos de otras IPs.
2. `pares.reservar(clavePar, ahora)`: si el par está bloqueado, se devuelve esa espera sin tocar
   `ips` (un intento rechazado con 429 no cuenta ni alarga el bloqueo de la IP).
3. `ips.reservar(claveIp, ahora)`: si la IP quedó bloqueada justo en ese instante (por concurrencia o
   por ser el intento que topa), se revierte la reserva del par con `pares.devolver(clavePar, ahora)`
   y se devuelve la espera de la IP.
4. Si ambos reservan, se devuelve `new Reserva(Duration.ZERO, ahora)`.

Descartado: reservar en `ips` antes que en `pares`. Ante una ráfaga concurrente sobre un par ya
bloqueado, las peticiones reservarían temporalmente en `ips` antes de revertir al chocar con `pares`,
pudiendo causar 429 momentáneos a otros correos de la misma IP.

### 3. `acierto` borra el par y devuelve solo el intento reservado en la IP

Como `reservar` anota el intento en `pares` e `ips` antes de verificar la contraseña (para evitar la
carrera de BCrypt de FIN-291), `acierto` cambia su firma a `acierto(String correo, String ip, Instant intento)`:
- En `pares`: borra la entrada completa del par (mismo comportamiento que FIN-291).
- En `ips`: **no** borra la entrada, sino que llama a `ips.devolver(claveIp, intento)`, quitando solo
  el intento que esta petición exitosa había reservado.

Así se cumplen a la vez los dos criterios del issue: un login correcto conserva los fallos previos de
la IP, y muchos usuarios legítimos detrás de la misma IP que entran bien nunca acumulan fallos ni se
bloquean. En `devolver(correo, ip, intento)` (error no-`INVALID_CREDENTIALS` o cancelación) se
devuelve el intento en ambos mapas.

Descartado: anotar fallos en `ips` solo después de fallar el BCrypt. Dejaría abierta la carrera
concurrente: una ráfaga simultánea de 100 correos distintos desde la misma IP pasaría toda la
comprobación antes de anotar el primer fallo y ejecutaría 100 BCrypt en paralelo.

### 4. Propiedades en `IntentosDeLoginProperties` y reutilización de `max-entradas`

Se agregan dos campos al record existente bajo `login.intentos`:
- `max-fallos-ip` (`LOGIN_INTENTOS_MAX_FALLOS_IP:30`), validado con `@Positive`.
- `ventana-ip` (`LOGIN_INTENTOS_VENTANA_IP:15m`), validado con `@NotNull @DurationMin(nanos = 1)`.

El conteo por IP reusa `max-entradas` (`10000`) como tope de memoria.

Descartado: agregar `max-entradas-ip` o un segundo `@ConfigurationProperties`. El issue pide solo
configurar el máximo por IP y su ventana, y reutilizar `max-entradas` mantiene acotada la memoria sin
multiplicar configuración.

### 5. Prueba en Bruno aislada con `X-Forwarded-For` sintética

En `bruno/auth-intentos/bloqueado-por-ip.yml`, el script `before-request` genera una IP sintética
única por corrida (rango de documentación `198.51.100.x` o `203.0.113.x` / derivada del timestamp) y
la envía como cabecera `X-Forwarded-For` en 30 intentos fallidos con correos distintos (`401`), para
que el request principal (intento 31º con otro correo distinto) verifique el `429` con `Retry-After`
entre 1 y 900.

Descartado: disparar los 30 fallos contra la IP real de `localhost` o bajar el límite en
`verificar-bruno.ps1`. Contaminar `localhost` haría fallar otros requests de la colección en corridas
repetidas, y bajar el límite en el script probaría una configuración distinta a la real.

## Risks / Trade-offs

- [Más de 30 logins legítimos simultáneos en vuelo desde la misma IP] → El 31º en vuelo vería 429
  por la reserva previa al BCrypt. Aceptable para el tráfico de la aplicación y necesario para cerrar
  la carrera de fuerza bruta.
- [Proxy de Vercel en producción (hecho conocido de FIN-6, 11-11-2026)] → Mientras el proxy del front
  no reenvíe la IP real del usuario, todos los usuarios web comparten la IP de salida de Vercel y
  comparten este tope de fallos; el ajuste del proxy se trata aparte.
- [Conteo en memoria por instancia] → Igual que FIN-291: se reinicia al desplegar o en arranque en
  frío y se multiplica si sube el máximo de instancias.
