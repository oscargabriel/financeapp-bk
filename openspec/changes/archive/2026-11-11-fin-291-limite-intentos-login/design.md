# Design

## Context

Ver `proposal.md`, *Why*. Tras FIN-38 y FIN-285, `AuthUseCase.login` tiene dos ramas y cada una pide una
verificación de hash al puerto reactivo: contra el hash guardado o contra el señuelo. El contrato del
429 viene decidido en el issue (`## Contrato`); aquí se decide cómo se cuenta y dónde vive.

La aplicación no tiene hoy ningún estado en memoria, ningún 429 y ningún código que lea la IP del
cliente. Cloud Run corre una sola instancia.

## Goals / Non-Goals

**Goals:**

- Que un atacante no pueda probar más de cinco contraseñas por ventana contra un par correo e IP,
  tampoco lanzándolas a la vez.
- Que el 429 no cueste un BCrypt ni una consulta.
- Que la memoria del conteo esté acotada, también frente a correos de un megabyte.

**Non-Goals:**

- Un límite que sobreviva al reinicio o se comparta entre instancias.
- Frenar una ráfaga de correos distintos desde una misma IP (ver *Open Questions*).

## Decisions

### 1. El conteo vive en un componente de `application`, sin puerto

`IntentosDeLogin`, en `core/application/usecase` junto a `ReglasDelAlta` y `AperturaDeSesion`, con el
`Clock` y su record de configuración. Guarda un `ConcurrentHashMap` y no toca nada externo: es Java
puro y se prueba con `RelojFijo`.

Descartado: un puerto de salida con un adapter en memoria. Sería la forma correcta si el conteo fuera
a la base o a un almacén compartido, que el usuario descartó; hoy agregaría una interfaz con una sola
implementación posible. Si sube el número de instancias, el puerto se extrae de esta clase.

### 2. El intento se reserva antes de verificar

`reservar(correo, ip)` cuenta el intento de forma atómica (`compute` sobre la clave) y contesta si
puede seguir o cuánto falta. Después el login hace lo de siempre, y según cómo termine:

- sesión abierta: `acierto`, que borra la entrada;
- `INVALID_CREDENTIALS`: nada, el intento reservado queda como fallo;
- cualquier otro error, o una suscripción cancelada porque el cliente cortó la conexión: `devolver`,
  que quita ese intento y no otro. Quien corta no recibe el veredicto, así que no gana intentos.

Descartado: mirar si está bloqueado, verificar, y anotar el fallo al final. Entre mirar y anotar pasa
un BCrypt, y cien peticiones lanzadas a la vez pasarían todas la comprobación: cien contraseñas
probadas en vez de cinco.

`reservar` entrega el intento reservado y `devolver` lo recibe: con dos peticiones del mismo par en
vuelo, quitar «el último» borraría el de la otra. Las dos cosas salieron de la revisión de código; el
primer diseño contaba como fallo la petición cortada, y un usuario con mala conexión podía bloquearse
sin haber fallado ninguna contraseña.

### 3. Qué guarda cada par y cuándo bloquea

Cada entrada guarda los instantes de sus intentos reservados, cinco como máximo. Al reservar:

- con cinco instantes y antes de `último + ventana`: está bloqueado, no se reserva nada y se devuelve
  lo que falta. Por eso insistir no alarga el bloqueo;
- con cinco instantes y pasado `último + ventana`: el bloqueo venció, la entrada se vacía y se reserva;
- con menos de cinco: se quitan los de más de una ventana de antigüedad y se agrega el de ahora.

Así el bloqueo dura quince minutos desde el último fallo contado, como dice el contrato, y no desde el
primero.

Descartado: un contador con la hora del primer fallo (ventana fija). Cuatro fallos al final de una
ventana y cuatro al principio de la siguiente serían ocho intentos en pocos minutos sin bloqueo.

### 4. La clave es un hash del correo y la IP

La clave del mapa es el SHA-256 de `correo normalizado + separador + IP`. `LoginRequest` no limita el
largo del correo, y el cuerpo admite hasta 1 MB: con el correo como clave, diez mil entradas podrían
pesar gigabytes. Con el hash cada entrada mide lo mismo, y de paso el mapa no retiene correos.

Descartado: validar el largo del correo en `LoginRequest`. Cambiaría el contrato del login (un correo
largo pasaría de 401 a 400), que el issue no pide.

### 5. El tope: primero los vencidos, después el más antiguo

Al insertar un par nuevo con el mapa en el tope, se recorren las entradas: se borran las vencidas y, si
ninguna lo estaba, la del intento más antiguo. El recorrido es de diez mil entradas como mucho y solo
ocurre en el tope.

Descartado:

- **No anotar pares nuevos con el mapa lleno.** Quien lo llene deja sin límite a todos los demás.
- **Responder 429 a los pares nuevos.** Quien lo llene le cierra el login a todos.

Precio: quien pueda mandar diez mil correos distintos puede sacar del mapa los fallos de un par y
ganarse intentos extra. Es caro (cada uno cuesta un BCrypt del servidor) y es justo lo que un tope por
IP frenaría (*Open Questions*).

### 6. La IP: el último valor de `X-Forwarded-For`

La lee el controlador y viaja en `LoginCommand`. Es el último valor de la cabecera, o la dirección
remota si no viene. En Cloud Run la conexión llega desde el proxy de Google, que agrega al final la IP
que observó; lo que el cliente escriba queda a la izquierda. Tomar el primero, que es lo que hace
`server.forward-headers-strategy` de Spring, dejaría al atacante cambiar de «IP» en cada intento.

Esto vale mientras el servicio se alcance directo por su URL. Con un balanceador delante, el último
valor sería el del balanceador y todos los clientes compartirían IP: el límite pasaría a ser solo por
correo. `docs/despliegue.md` lo deja escrito.

Riesgo: la posición no está en la documentación oficial de Cloud Run; sale de pruebas publicadas por
usuarios. Se comprueba con un intento real tras el pase a producción (ver *Open Questions*).

### 7. El 429 es una categoría nueva con una excepción que lleva la espera

`ErrorCategory.TOO_MANY_REQUESTS` sale como 429 en `statusDe`. `DemasiadasPeticionesException` extiende
`DomainException` y lleva la espera; su `case` va antes del de `DomainException` en el switch de
`WebExceptionHandler`, como pide `AGENTS.md`, y agrega `Retry-After` con los segundos redondeados hacia
arriba, mínimo 1. Vive en `compartido` porque FIN-293 la reusa para la cuota del asistente.

Descartado: un campo opcional de espera en `DomainException`. Todas las demás lo llevarían vacío.

La política CORS expone `Retry-After` (`Access-Control-Expose-Headers`). Sin eso, un cliente de
navegador en otro origen recibe el 429 pero no puede leer la cabecera, y el contrato la promete. Salió
al implementar; no se expone ninguna otra cabecera.

### 8. El 429 no escribe el correo en el log

El bloqueo se registra con `warn`, sin el correo ni la IP: el `requestId` ya enlaza con la petición.

## Risks / Trade-offs

- [El conteo se pierde en cada despliegue o arranque en frío] → aceptado por el usuario al elegir la
  memoria. Con mínimo 0 instancias, una pausa de minutos sin tráfico lo reinicia.
- [Con más de una instancia el límite se multiplica] → hoy es una; queda escrito en *Escalado* de
  `docs/despliegue.md` y en `AGENTS.md`.
- [Varias personas detrás de la misma IP y el mismo correo] → comparten conteo, que es lo que se quiere.
- [La colección de Bruno hace logins fallidos a propósito] → cada correo falla una vez, lejos de cinco.
  Los requests nuevos usan un correo distinto en cada corrida, para que repetirla contra una app que
  sigue levantada no encuentre el par bloqueado.

## Open Questions

Resueltas al aprobar, el 11-11-2026:

- **Tope por IP.** No entra en este issue: ampliaría el contrato con otro motivo de 429. Queda como
  FIN-306, en `pendiente`, para que el usuario decida si lo toma.
- **El front y la URL del servicio.** Se implementa con el último valor de `X-Forwarded-For`, que
  supone que el front llama directo a la URL de Cloud Run. Queda como comprobación del usuario tras el
  pase a producción: un login fallido real y la IP que registra el servicio. Si pasa por otro proxy, la
  IP se toma de otra posición.
