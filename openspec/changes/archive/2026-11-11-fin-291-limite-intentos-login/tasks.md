# Tasks

Mapa (paquete base `com.oscargabriel.financeapp`):

- `compartido/domain/exceptions/`: `ErrorCodes` (enum con su código como texto), `ErrorCategory`
  (seis valores) y `DomainException` (categoría más lista de `DomainError`; el mensaje es la clave del
  texto).
- `compartido/infrastructure/adapter/in/web/WebExceptionHandler`: el switch de `renderErrorResponse`
  (`:98-155`, `case DomainException` en `:100`), `statusDe(ErrorCategory)` (`:177-185`) y
  `respond(ErrorResponse, HttpStatus, Locale)` (`:240`), que hoy no pone cabeceras. Tests:
  `WebExceptionHandlerTest` y `WebExceptionHandlerIT`.
- `src/main/resources/messages.properties` y `messages_en.properties`: las claves `error.auth.*`
  (`error.auth.credenciales-incorrectas` en `:39`).
- `core/application/config/`: records `@Validated @ConfigurationProperties` (`SesionProperties`,
  `StatusProperties`, `TasasProperties`, `AdmitidosProperties`), cada uno con su `*PropertiesTest`.
  `CloudRunConfigTest` (`compartido/infrastructure/config/`) lee el `application.yaml` de `main`.
- `core/application/usecase/`: `AuthUseCase.login` (dos ramas, cada una con
  `hasher.matches(...)` reactivo; el error es `credencialesInvalidas()`), y los componentes
  `ReglasDelAlta` y `AperturaDeSesion` (`@Component`, `@AllArgsConstructor`) como modelo del nuevo.
- `core/domain/model/LoginCommand(email, password)`; lo arma `LoginRequest.toCommand()`
  (`core/infrastructure/adapter/in/web/dto/`) y lo recibe `AuthPort.login`.
- `core/infrastructure/adapter/in/web/AuthController.login` (`:41-44`), con `@Valid @RequestBody`.
  Test: `AuthControllerTest` (`@WebFluxTest` con el puerto mockeado).
- `src/main/resources/application.yaml` (`status:` en `:87`, `registro:` en `:92`) y
  `src/test/resources/application.yaml` (`status:` en `:45`).
- `docs/api/auth.md` (`### POST /api/auth/login` en `:101`, sus errores desde `:141`),
  `docs/api/generalidades.md` (tabla de `## Errores`, `:131`) y `docs/api/contrato-api.md` (`:16`).
- `bruno/auth/` tiene 37 requests con `seq` encadenados y Basic en su `folder.yml`; la última carpeta
  de la colección es `pending-installments` (`seq: 26`). `bruno/auth/login-password-incorrecta.yml` es
  el modelo de un login fallido.

## 1. El 429 en los errores comunes

Skills: `java-exceptions`.

- [x] 1.1 Tests primero, fallando, en `WebExceptionHandlerTest`: una
  `DemasiadasPeticionesException` con 90 segundos de espera sale como 429, con el cuerpo común,
  `code` `TOO_MANY_REQUESTS`, el `field` recibido y `Retry-After: 90`; con 200 ms de espera,
  `Retry-After: 1`; con 61,2 s, `Retry-After: 62`; y la descripción en español y en inglés según
  `Accept-Language`. Una `DomainException` de otra categoría sigue saliendo sin `Retry-After`.
- [x] 1.2 `ErrorCodes.TOO_MANY_REQUESTS`, `ErrorCategory.TOO_MANY_REQUESTS` (429 en `statusDe`) y
  `compartido/domain/exceptions/DemasiadasPeticionesException` (extiende `DomainException`, recibe la
  clave del texto, el `field` y la espera como `Duration`). En `WebExceptionHandler`, su `case` antes
  del de `DomainException`, con `Retry-After` en segundos redondeados hacia arriba y mínimo 1
  (design.md, decisión 7). Clave `error.auth.demasiados-intentos` en los dos `messages*.properties`.
  Verificar: `.\gradlew.bat test --tests "*WebExceptionHandlerTest" --tests "*WebExceptionHandlerIT"`
  en verde, y el test que compara las claves de los dos idiomas.

## 2. El conteo y su configuración

Skills: `java-architect`.

- [x] 2.1 Tests primero, fallando: `core/application/config/IntentosDeLoginPropertiesTest`, con la
  forma de `SesionPropertiesTest` (cero o negativo en `max-fallos` y `max-entradas`, ventana en cero,
  negativa o que no es una duración: el contexto no arranca y el error nombra la clave), y en
  `CloudRunConfigTest` los tres defaults (5, 15 minutos, 10 000).
- [x] 2.2 `core/application/config/IntentosDeLoginProperties(int maxFallos, Duration ventana, int maxEntradas)`
  con prefijo `login.intentos`. En `application.yaml` de `main`,
  `max-fallos: ${LOGIN_INTENTOS_MAX_FALLOS:5}`, `ventana: ${LOGIN_INTENTOS_VENTANA:15m}` y
  `max-entradas: ${LOGIN_INTENTOS_MAX_ENTRADAS:10000}`, con su comentario; los tres valores fijos en
  el `application.yaml` de test. Verificar: los dos tests de 2.1 en verde.
- [x] 2.3 Tests primero, fallando, en `core/application/usecase/IntentosDeLoginTest`, con `RelojFijo`
  y un record de configuración pequeño (3 fallos, 15 minutos, 4 entradas): reservar hasta el máximo
  deja seguir y el siguiente devuelve lo que falta; bloqueado no reserva ni alarga la espera, que baja
  con el reloj; a `último + ventana` vuelve a dejar; `acierto` borra; `devolver` quita solo el último
  intento; un intento de más de una ventana deja de contar; otra IP y otro correo no comparten
  conteo; el correo con mayúsculas o espacios distintos lo normaliza quien llama, y aquí dos textos
  distintos son dos pares; en el tope se descartan primero los vencidos y, sin vencidos, el del
  intento más antiguo, y el mapa nunca pasa del tope; con 16 hilos reservando a la vez el mismo par,
  solo el máximo configurado recibe permiso.
- [x] 2.4 `core/application/usecase/IntentosDeLogin` (`@Component`, `@AllArgsConstructor`, con `Clock`
  e `IntentosDeLoginProperties`): `Duration reservar(String correo, String ip)` (cero si puede
  seguir), `void acierto(...)` y `void devolver(...)`, sobre un `ConcurrentHashMap` con `compute`, la
  clave como SHA-256 del par y las reglas de design.md, decisiones 2 a 5. Verificar:
  `.\gradlew.bat test --tests "*IntentosDeLoginTest"` en verde.

## 3. El login cuenta y bloquea

Skills: `java-architect`, `java-exceptions`, `bruno-cli`.

Arrastra: `LoginCommand`, usado en 6 archivos.

Riesgo: ítem 2 (autenticación: el login puede rechazar antes de verificar), ítem 3 (contrato: status y
código nuevos en `POST /api/auth/login`) e ítem 4 (concurrencia: la reserva del intento). Los cubren
`AuthUseCaseTest`, `AuthControllerTest`, `IntentosDeLoginTest` y `bruno/auth-intentos/`.

- [x] 3.1 Requests de Bruno primero, fallando, en una carpeta nueva `bruno/auth-intentos/` (`seq: 27`,
  Basic en su `folder.yml` como `bruno/auth/`): `fallo-1.yml` a `fallo-5.yml`, que esperan 401
  `INVALID_CREDENTIALS` con un correo `@bruno.local` distinto en cada corrida (el primero lo arma en
  un script previo y lo guarda en una variable de la colección); `bloqueado.yml`, que espera 429,
  `TOO_MANY_REQUESTS` en `credentials` y `Retry-After` entre 1 y 900; y `otro-correo.yml`, con otro
  correo desde la misma máquina, que espera 401. El `docs:` de la carpeta dice por qué el correo
  cambia en cada corrida.
- [x] 3.2 Tests primero, fallando:
  - `core/infrastructure/adapter/in/web/IpDelClienteTest`: el último valor de `X-Forwarded-For` con
    uno, con varios separados por comas y con la cabecera repetida; espacios alrededor; sin cabecera,
    la dirección remota; sin ninguna de las dos, un valor fijo.
  - `AuthControllerTest`: el login pasa al puerto un `LoginCommand` con la IP del último valor de
    `X-Forwarded-For`; y cuando el puerto falla con `DemasiadasPeticionesException`, la respuesta es
    429 con `TOO_MANY_REQUESTS` en `credentials` y `Retry-After`.
  - `AuthUseCaseTest.Login`, con `IntentosDeLogin` como `@Mock`: bloqueado responde el 429 sin tocar
    `usuarios`, `hasher` ni `aperturaDeSesion`; el login correcto llama a `acierto` con el correo
    normalizado y la IP; la contraseña incorrecta, el correo sin cuenta y el usuario sin contraseña no
    llaman ni a `acierto` ni a `devolver`; un error de `usuarios.findActiveByEmail` o de
    `aperturaDeSesion.abrir` llama a `devolver`. Los tests de hoy siguen afirmando lo mismo, con
    `reservar` devolviendo cero.
- [x] 3.3 `LoginCommand` gana `clientIp`; `LoginRequest.toCommand(String clientIp)`;
  `core/infrastructure/adapter/in/web/IpDelCliente` (final, método estático sobre `ServerHttpRequest`,
  design.md, decisión 6); `AuthController.login` recibe el `ServerHttpRequest` y la pasa.
  `AuthUseCase.login`: reserva dentro del `Mono.defer`, antes de consultar; bloqueado emite
  `DemasiadasPeticionesException` con `error.auth.demasiados-intentos` en `credentials` y un `warn`
  sin correo ni IP; después, `acierto` al abrir la sesión y `devolver` ante un error que no sea
  `INVALID_CREDENTIALS` (design.md, decisiones 2 y 8). Las dos ramas de la verificación no cambian.
  Verificar: `.\gradlew.bat test --tests "*AuthUseCaseTest" --tests "*AuthControllerTest" --tests "*IpDelClienteTest" --tests "*ArquitecturaTest"`
  en verde.
- [x] 3.4 Contrato: en `docs/api/auth.md`, el 429 del login con su `Retry-After`, qué cuenta y qué no;
  en `docs/api/generalidades.md`, la fila del 429 `TOO_MANY_REQUESTS` en la tabla de errores; y la
  fila del login de `docs/api/contrato-api.md` si nombra sus respuestas. Tiene que coincidir con el
  `## Contrato` del issue (está en `proposal.md`, *What Changes*). Verificar:
  `grep -n "TOO_MANY_REQUESTS" docs/api/*.md`.
- [x] 3.5 `bruno-personal/`: el login no cambia de ruta, cuerpo ni autenticación, así que su request
  sigue valiendo; se lee con `Read` para confirmarlo y no se copian ahí los requests de
  `auth-intentos/`, que bloquearían un correo durante quince minutos contra la base real.

## 4. Documentación

Skills: ninguna de la tabla.

- [x] 4.1 `docs/arquitectura.md`, *Configuración local*: las tres claves `login.intentos.*`.
  `docs/despliegue.md`: las tres variables con su default, junto a `REGISTRO_ADMITIDOS_ENABLED`; en
  *Escalado*, que el conteo es por instancia y se pierde al reiniciar; y que la IP sale del último
  valor de `X-Forwarded-For`, que deja de servir con un balanceador delante. `AGENTS.md`, en la viñeta
  del pool de *Configuración y arranque*: al subir el máximo de instancias también se revisa el límite
  de intentos del login, que cuenta por instancia. Solo la regla, sin historia. Verificar:
  `grep -n "login.intentos\|LOGIN_INTENTOS" docs/arquitectura.md docs/despliegue.md`.

## 4b. El navegador puede leer Retry-After

Skills: `java-security`.

Riesgo: ítem 2 (CORS: cambia la política común a las tres cadenas). Lo cubren `SecurityConfigTest` y
`AuthControllerTest`.

- [x] 4b.1 Tests primero, fallando: en `compartido/infrastructure/config/SecurityConfigTest`, los dos
  tests de hoy (`conAsteriscoPermiteCualquierOrigenSinCredenciales` y
  `conListaExplicitaPermiteSoloEsosOrigenesSinCredenciales`) afirman además que las cabeceras
  expuestas son exactamente `Retry-After`; y en `AuthControllerTest`, el 429 del login pedido con una
  cabecera `Origin` trae `Access-Control-Expose-Headers: Retry-After`.
- [x] 4b.2 `SecurityConfig.corsConfigurationSource()`: `setExposedHeaders(List.of("Retry-After"))`, con
  un comentario que diga por qué (sin ella un cliente de navegador no puede leer la espera del 429).
  `docs/api/generalidades.md`, sección *CORS*: la política expone `Retry-After`. Verificar:
  `.\gradlew.bat test --tests "*SecurityConfigTest" --tests "*AuthControllerTest" --tests "*TransactionsIT" --tests "*JwtSecurityIT"`
  en verde.

## 5. Verificación

- [x] 5.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura sobre el umbral.
- [x] 5.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos reales: `bruno/auth-intentos/` completa, y `bruno/auth/`, `bruno/users/`,
  `bruno/auth-google/` y `bruno/errors/` sin ningún 429.

## 6. Tras la revisión de código

Skills: ninguna de la tabla.

Riesgo: ítem 4 (concurrencia: qué intento se devuelve y cuándo). Lo cubren `IntentosDeLoginTest` y
`AuthUseCaseTest`.

- [x] 6.1 Tests primero, fallando:
  - `IntentosDeLoginTest`: con dos intentos reservados del mismo par, devolver el primero deja el
    segundo (se distingue por cuándo vence el que queda); devolver un intento cuya entrada ya se borró
    con `acierto` y volvió a empezar con otro intento no quita ese otro; devolver dos veces el mismo
    intento solo quita uno.
  - `AuthUseCaseTest.Login`: si la suscripción se cancela mientras se verifica la contraseña
    (`StepVerifier` con `thenCancel` y un `hasher.matches` que no termina), se llama a `devolver` con
    el intento reservado, y no a `acierto`.
- [x] 6.2 `IntentosDeLogin.reservar` devuelve, además de la espera, el intento que reservó (un record
  pequeño anidado, con la espera y el instante), y `devolver` lo recibe y quita ese instante de la
  entrada si sigue ahí; si no está, no quita nada. `AuthUseCase.login`: además del `doOnError`,
  `doOnCancel` devuelve el intento (design.md, decisión 2). Los tests de hoy de las dos clases se
  ajustan a la firma sin cambiar lo que afirman. Verificar:
  `.\gradlew.bat test --tests "*IntentosDeLoginTest" --tests "*AuthUseCaseTest" --tests "*ArquitecturaTest"`
  en verde.
