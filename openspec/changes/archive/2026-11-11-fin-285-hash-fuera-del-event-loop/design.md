# Design

## Context

Ver `proposal.md`, *Why*. `PasswordHasherPort` es síncrono (`String hash`, `boolean matches`) y lo
llaman seis sitios de dos casos de uso, todos dentro de un operador de Reactor que corre en el hilo de
Netty de la conexión a la base. La cadena Basic usa `httpBasic` con un `MapReactiveUserDetailsService`
de un solo usuario, cuya clave se hashea al arrancar con el `PasswordEncoder` de los usuarios. El
autenticador de Spring Security que lo atiende ya cambia a `boundedElastic` antes de verificar
(comprobado en `spring-security-core` 7.1.1), así que ese BCrypt no detiene el event loop: cuesta CPU y
latencia en cada petición a `/auth/*` y `/status`.

## Goals / Non-Goals

**Goals:**

- Que BCrypt no pueda correr en un hilo no bloqueable, por construcción y no por disciplina.
- Que la cadena Basic no calcule un hash por petición, sin perder la comparación en tiempo constante.

**Non-Goals:**

- Acotar cuántos BCrypt simultáneos admite la instancia (FIN-291).
- Cambiar el algoritmo, el costo o los hashes guardados.

## Decisions

### 1. El puerto es reactivo y el cambio de hilo vive en el adapter

`PasswordHasherPort.hash` devuelve `Mono<String>` y `matches`, `Mono<Boolean>`. `decoyHash()` sigue
síncrono: devuelve un valor ya calculado. `BCryptPasswordHasherAdapter` envuelve cada cálculo en
`Mono.fromCallable(...).subscribeOn(...)`. `Mono` en la firma de un puerto del dominio es el
acoplamiento que `AGENTS.md` ya acepta.

Con el puerto reactivo, un caso de uso no tiene cómo ejecutar BCrypt en su hilo: lo único que puede
hacer con el resultado es componerlo. El test que pide el issue («falla si vuelve a correr en un hilo
no bloqueable») queda en un solo sitio, el del adapter, y cubre los seis usos y los que vengan.

Descartado:

- **Dejar el puerto síncrono y envolver cada llamada en el caso de uso**
  (`Mono.fromCallable(() -> hasher.matches(...)).subscribeOn(...)`). Son seis sitios hoy; el séptimo se
  escribe sin envolver y ningún test lo nota, porque BlockHound no ve CPU. Además el caso de uso
  elegiría el scheduler, que es infraestructura.
- **Un `publishOn` antes del operador que hashea.** Depende de la posición en la cadena: un operador
  agregado después de una consulta vuelve al hilo de Netty sin que se vea en el código.

El puerto reactivo no impide que alguien inyecte el `PasswordEncoder` en un caso de uso y lo llame
directo. Eso lo cierra una regla de `ArquitecturaTest`, agregada tras la revisión de código: fuera del
adapter del hasher y de la configuración que declara el bean, nadie depende de `PasswordEncoder`.

Las llamadas al puerto van dentro de una lambda (`flatMap`, `filterWhen`, `Mono.defer`), nunca como
argumento evaluado al ensamblar: los tests que verifican que no se hashea en un rechazo cuentan la
invocación del puerto, no la suscripción.

### 2. El cálculo va a `Schedulers.boundedElastic()`

Es el grupo que la aplicación ya usa para lo que no puede ir en el event loop (`ResumenJasperAdapter`,
`WebExceptionHandler`) y el que Spring Security usa para este mismo cálculo. Sus hilos admiten bloqueo,
que hace falta además del costo de CPU: al hashear, BCrypt genera la sal con `SecureRandom`, que en
Linux lee `/dev/urandom` y BlockHound lo marca en un hilo no bloqueable.

Descartado:

- **`Schedulers.parallel()`.** Sus hilos son no bloqueables: ahí la sal del alta falla en el CI, y es
  el grupo que atiende los temporizadores de Reactor.
- **Un scheduler propio con pocos hilos y cola acotada**, para que una ráfaga de logins no pida más CPU
  de la que hay. Trae un límite de cola que hay que traducir a una respuesta, un ciclo de vida y dos
  números que ajustar, para una carga que hoy no existe: una instancia y un puñado de usuarios. El
  freno a la ráfaga es el límite de intentos de FIN-291, que rechaza antes de calcular.

### 3. La cadena Basic compara con un autenticador propio, que no es un bean

Clase nueva `AutenticacionBasic`, junto a `AutenticacionDelWebhook` y con su misma forma: un
`ReactiveAuthenticationManager` que compara los bytes UTF-8 del usuario y de la clave con
`MessageDigest.isEqual(esperado, recibido)`. Hace siempre las dos comparaciones y las une con `&`, sin
cortocircuito, para que la respuesta no tarde distinto según cuál falló; el valor esperado va de primer
argumento, que es el que fija cuánto dura la comparación. La cadena lo recibe con
`httpBasic(basic -> basic.authenticationManager(...))`: el filtro, el lector de la cabecera y el entry
point siguen siendo los de Spring, y el 401 no cambia. El autenticado lleva el rol `SERVICE`, como hoy.

El bean `basicUserDetailsService` se borra. El autenticador **no se publica como bean**: un
`ReactiveAuthenticationManager` en el contexto es el que `ServerHttpSecurity` toma por defecto para
cualquier cadena que no declare el suyo, y la credencial compartida podría acabar sirviendo donde no
debe. Un test comprueba que el contexto no tiene ningún `ReactiveUserDetailsService`: ni el borrado ni
uno que Spring Boot cree por su cuenta al no encontrar otro.

Descartado:

- **Conservar el usuario en memoria con un `PasswordEncoder` que no hashee.** `NoOpPasswordEncoder`
  compara con `equals`, que no es en tiempo constante, y un segundo `PasswordEncoder` en el contexto
  choca con el del hasher.
- **Un filtro propio como el del webhook.** Habría que reescribir la lectura de la cabecera
  `Authorization: Basic`, que Spring ya hace bien.

### 4. La credencial vacía se rechaza al arrancar

`AutenticacionBasic` valida al construirse que el usuario y la clave no estén en blanco, y lanza un
`IllegalStateException` que nombra la propiedad y no lleva ningún valor, como `validado(secreto)` del
webhook. Hoy el usuario vacío ya impedía el arranque, porque `User.withUsername("")` no se construye; al
quitar esa clase la comprobación se perdería. Extenderla a la clave cuesta una línea y cierra un hueco
real: con `BASIC_PASSWORD=` la credencial compartida era solo el nombre de usuario.

Descartado: exigir una longitud mínima, como los 32 caracteres del secreto del webhook. Rompería el
arranque de un servicio que hoy funciona con una clave más corta, y esa decisión es del usuario.

## Risks / Trade-offs

- [Una ráfaga de logins lleva varios BCrypt a la vez a `boundedElastic` y le quita CPU al resto] → es
  mejor que hoy, donde cada uno detiene un hilo de Netty entero; lo acota FIN-291.
- [La clave Basic queda en memoria en claro, y antes quedaba hasheada] → ya está en claro en el
  entorno del proceso, de donde se lee; el hash en memoria no protegía de quien pueda leerla.
- [Después del cálculo la cadena sigue en un hilo de `boundedElastic` hasta la siguiente consulta] → es
  solo la suscripción a la consulta, que devuelve el control enseguida; el `requestId` viaja en el
  Reactor Context y `ReactorMdcHook` lo copia en cualquier hilo.
- [Spring Boot podría crear un usuario por defecto al no encontrar un `ReactiveUserDetailsService`] →
  no debería, porque el contexto tiene un `ReactiveJwtDecoder`; y aunque lo creara, ninguna cadena lo
  usaría. El test de la decisión 3 lo detecta.
