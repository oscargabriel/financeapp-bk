# Tasks

Mapa (paquete base `com.oscargabriel.financeapp`):

- `core/domain/port/out/PasswordHasherPort`: `String hash(String)`, `boolean matches(String, String)`
  y `String decoyHash()`. Lo implementa solo
  `core/infrastructure/adapter/out/security/BCryptPasswordHasherAdapter` (`@Component`, constructor
  explícito que calcula el señuelo). Su test, `BCryptPasswordHasherAdapterTest`, lo construye con
  `new BCryptPasswordEncoder()` y hoy afirma sobre valores síncronos.
- `core/application/usecase/AuthUseCase`:
  - `login` (`:82-92`): `findActiveByEmail → filter(passwordHash != null) → flatMap(matches ? abrir : error)`
    y `switchIfEmpty(Mono.defer(matches contra decoyHash; error))`.
  - `register` (`:65`): `.then(Mono.fromSupplier(() -> nuevoUsuario(command, email, moneda)))`, y
    `nuevoUsuario` (`:155`) llama a `hasher.hash(command.password())` al armar el `User`.
  - `nuevoUsuarioDeGoogle` (`:204`) no hashea y no cambia.
- `core/application/usecase/UserUseCase`:
  - `changePassword` (`:105-112`): `.filter(hash -> hasher.matches(actual, hash))` y después
    `usuarios.updatePassword(userId, hasher.hash(nueva))`.
  - `setFirstPassword` (`:122-133`): `hasher.hash(nueva)` como argumento de `usuarios.setFirstPassword`,
    después de `confirmarIdentidad`.
  - `autorizarCorreo` (`:157-172`): `.filter(hash -> hasher.matches(claveActual, hash))`.
- Tests de los casos de uso, con `hasher` como `@Mock`: `AuthUseCaseTest` (stubs en `:329`, `:397`,
  `:445`, `:480`, `:505`; verificaciones en `:388`, `:415-416`, `:450-452`, `:468`, `:500`) y
  `UserUseCaseTest` (stubs en `:292`, `:400`, `:507-508`, `:522`, `:570`, `:632`, `:685`;
  `verify(hasher, never())` en `:527`, `:540`, `:697` y `verifyNoInteractions(hasher)` en `:133`,
  `:309`, `:346`, `:358`).
- `compartido/infrastructure/config/SecurityConfig`: `basicSecurityFilterChain` con
  `.httpBasic(basic -> basic.authenticationEntryPoint(entryPoint))`, el bean `basicUserDetailsService`
  (`MapReactiveUserDetailsService`, rol `SERVICE`) y el bean `passwordEncoder()`.
- `compartido/infrastructure/config/AutenticacionDelWebhook`: el modelo de la clase nueva (final,
  package-private, constructor privado, `validado(...)`, `MessageDigest.isEqual(esperado, recibido)`,
  `BadCredentialsException` con mensaje fijo).
- Tests de la cadena: `compartido/infrastructure/adapter/in/web/JwtSecurityIT`
  (`@SpringBootTest` con servidor real), `telegram/.../TelegramWebhookIT`,
  `core/.../StatusControllerTest` (`@WebFluxTest` que importa `SecurityConfig`, `JwtConfig` y
  `SesionSiempreAbierta`) y `compartido/support/BasicMother` (`cabecera()`,
  `cabeceraConClaveIncorrecta()`). Las credenciales de la suite están en
  `src/test/resources/application.yaml` (`spring.security.basic`).
- No cambian `docs/api/`, `bruno/`, `bruno-personal/`, `messages*.properties`, `application.yaml` ni
  `deployment/Dockerfile` (ya pasa `BASIC_USERNAME` y `BASIC_PASSWORD` con valor al entrenamiento).

## 1. El puerto del hasher es reactivo y el adapter cambia de hilo

Skills: `java-architect`.

Arrastra: `PasswordHasherPort`, usado en 6 archivos.

- [x] 1.1 Tests primero, fallando, en `BCryptPasswordHasherAdapterTest`, con `StepVerifier`:
  - Nuevos `hasheaFueraDelHiloQueLoPide` y `verificaFueraDelHiloQueLoPide`: el adapter se construye
    con un `PasswordEncoder` de prueba que delega en uno real y anota
    `Schedulers.isInNonBlockingThread()` en cada `encode` y `matches`; la llamada al adapter se hace
    dentro de `Mono.defer(...)` suscrito con `subscribeOn(Schedulers.parallel())`, y lo anotado es
    `false`. La anotación del `encode` del constructor (el señuelo) no cuenta: se toma después de
    construir.
  - Los que ya existen pasan a leer el `Mono`: `devuelveUnHashVerificableQueNoContieneLaClave`,
    `noRepiteElHashParaLaMismaClave`, `reconoceLaClaveQueGeneroElHash`, `rechazaCualquierOtraClave`,
    `elSenueloEsUnHashDelMismoAlgoritmoYCostoQueElEncoder` y `verificaElHashDelUsuarioDePruebas` (este
    último cubre el criterio «no cambia ningún hash guardado»). Los dos del señuelo que no llaman a
    `hash` ni a `matches` siguen iguales.
- [x] 1.2 `PasswordHasherPort`: `Mono<String> hash(String)` y `Mono<Boolean> matches(String, String)`,
  con su comentario (el cálculo no corre en el hilo de quien se suscribe); `decoyHash()` sigue
  síncrono. `BCryptPasswordHasherAdapter`: cada uno es
  `Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())` (design.md, decisiones 1 y 2).
  Verificar: `.\gradlew.bat test --tests "*BCryptPasswordHasherAdapterTest"` en verde.
- [x] 1.3 `AuthUseCase` y `AuthUseCaseTest`. Primero los stubs y las verificaciones del test
  (`thenReturn(Mono.just(...))`); los conteos no cambian: `times(1)` contra el hash guardado,
  `never()` contra el señuelo en el login correcto y en la clave incorrecta, una verificación contra
  el señuelo sin usuario o sin contraseña, y `elSenueloNoAbreSesion`. Después el código:
  - `login` conserva las dos ramas: con hash guardado,
    `hasher.matches(...).flatMap(coincide -> coincide ? abrir : error)`; sin hash, dentro del
    `switchIfEmpty(Mono.defer(...))`, `hasher.matches(clave, hasher.decoyHash()).then(error)`.
  - `register`: el hash se pide dentro de la cadena, después de las validaciones que hoy van antes de
    `nuevoUsuario`, y `nuevoUsuario` lo recibe como parámetro en vez de calcularlo.
  - Ninguna llamada al puerto queda como argumento evaluado al ensamblar (design.md, decisión 1).
  Verificar: `.\gradlew.bat test --tests "*AuthUseCaseTest"` en verde.
- [x] 1.4 `UserUseCase` y `UserUseCaseTest`, igual: primero los stubs, sin cambiar lo que cada test
  afirma (`never().hash` cuando la clave actual no coincide o la identidad no se confirma,
  `never().matches` y `verifyNoInteractions(hasher)` donde están). Después el código:
  `changePassword` y `autorizarCorreo` con `filterWhen(hash -> hasher.matches(...))`;
  `changePassword` y `setFirstPassword` piden el hash nuevo con un `flatMap` justo antes de guardar,
  en el mismo punto de la cadena que hoy. Verificar: `.\gradlew.bat test --tests "*UserUseCaseTest"`
  en verde, y `.\gradlew.bat test --tests "*ArquitecturaTest"`.

## 2. La cadena Basic compara sin BCrypt

Skills: `java-security`.

Riesgo: ítem 2 (autenticación: cambia cómo se verifica la credencial de la cadena Basic). Lo cubren
`AutenticacionBasicTest`, `JwtSecurityIT`, `TelegramWebhookIT` y `StatusControllerTest`.

- [x] 2.1 Tests primero, fallando:
  - Nuevo `compartido/infrastructure/config/AutenticacionBasicTest`, sobre el
    `ReactiveAuthenticationManager` que entrega la clase, con `StepVerifier`: usuario y clave correctos
    autentican con el usuario como principal, sin credenciales y con la autoridad `ROLE_SERVICE`;
    clave incorrecta, usuario incorrecto con la clave correcta, los dos incorrectos y valores de otra
    longitud (más cortos, más largos, vacíos) terminan en `BadCredentialsException` con un mensaje fijo
    que no contiene lo recibido ni lo esperado. Y al construir: usuario vacío o en blanco, y clave
    vacía o en blanco, lanzan `IllegalStateException` que nombra `spring.security.basic.username` o
    `spring.security.basic.password` y no contiene ninguno de los dos valores.
  - `JwtSecurityIT`: nuevo `noHayUnUsuarioEnMemoriaQueAutentique` (el `ApplicationContext` no tiene
    beans de `ReactiveUserDetailsService` ni de `ReactiveAuthenticationManager`), que falla hoy; y
    nuevo `devuelve401ConElUsuarioBasicEquivocadoYLaClaveCorrecta` contra `/api/status`, con el mismo
    cuerpo y el reto `Basic` que la clave incorrecta, que ya pasa hoy y prueba que sigue igual.
    `BasicMother` gana `cabeceraConUsuarioIncorrecto()`.
- [x] 2.2 `AutenticacionBasic` (final, package-private, junto a `AutenticacionDelWebhook`): valida al
  construir y entrega el autenticador que compara usuario y clave con
  `MessageDigest.isEqual(esperado, recibido)`, las dos comparaciones siempre y unidas con `&`
  (design.md, decisiones 3 y 4). `SecurityConfig`: `basicSecurityFilterChain` recibe el usuario y la
  clave con `@Value` y pasa el autenticador con `basic.authenticationManager(...)`; se borra el bean
  `basicUserDetailsService` con sus imports; el autenticador no se publica como bean; el Javadoc de la
  clase y el del bean `passwordEncoder` quedan al día. Si
  `noHayUnUsuarioEnMemoriaQueAutentique` sigue en rojo porque Spring Boot crea un usuario por
  defecto, se para y se reporta: no se excluye ninguna autoconfiguración por cuenta propia.
  Verificar: `.\gradlew.bat test --tests "*AutenticacionBasicTest" --tests "*JwtSecurityIT" --tests "*TelegramWebhookIT" --tests "*StatusControllerTest"`
  en verde (el criterio «ni un JWT ni el secreto de Telegram sirven en las rutas del Basic» lo cubren
  `JwtSecurityIT.devuelve401EnElStatusConUnTokenValido`, `elRefrescoYElLogoutNoAceptanUnTokenValido`,
  `lasRutasDeGoogleNoAceptanUnTokenValido` y `elSecretoDelWebhookNoAbreElStatus`).

## 3. Documentación

Skills: ninguna de la tabla.

- [x] 3.1 `docs/arquitectura.md`, sección *Seguridad*: la fila `@Order(0)` de la tabla dice que el
  usuario y la clave se comparan en tiempo constante (`AutenticacionBasic`), sin usuario en memoria ni
  BCrypt. `AGENTS.md`, en *Configuración y arranque*, después de la viñeta «Tres cadenas y ninguna ruta
  pública»: una viñeta con la regla, sin historia: BCrypt es solo para contraseñas de usuarios y
  siempre por `PasswordHasherPort`, que es reactivo y lo saca del event loop; nadie inyecta el
  `PasswordEncoder` fuera de su adapter; la credencial Basic y el secreto de Telegram se comparan en
  tiempo constante, sin `UserDetailsService`. Verificar: `grep -n "MapReactiveUserDetailsService" docs AGENTS.md -r`
  sin resultados.

## 4. Verificación

- [x] 4.1 `.\gradlew.bat build` en verde, con el conteo de tests y la cobertura sobre el umbral.
- [x] 4.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos reales. Contra la app real prueban este change `bruno/system/status`,
  `status-sin-credenciales` y `status-con-bearer` (la cadena Basic con la credencial del entorno),
  `bruno/auth/login`, `login-password-incorrecta`, `login-usuario-inexistente` y `registro` (verificar
  y hashear), y `bruno/users/cambiar-clave`, `cambiar-clave-equivocada`, `cambiar-correo` y
  `cambiar-correo-clave-equivocada`.

## 5. Tras la revisión de código

Skills: ninguna de la tabla.

- [x] 5.1 Regla de arquitectura, con su test primero y fallando: `ReglasDeArquitectura` gana
  `soloElHasherUsaElPasswordEncoder(raiz)`: ninguna clase fuera de
  `..infrastructure.adapter.out.security..` y de `..infrastructure.config..` depende de
  `org.springframework.security.crypto.password.PasswordEncoder`. `ArquitecturaTest` gana
  `soloElAdapterDelHasherUsaElPasswordEncoder` sobre la aplicación y, en `Ejemplos`,
  `passwordEncoderDetectaUnCasoDeUsoQueLoInyecta`, con un ejemplo nuevo
  `src/test/java/com/oscargabriel/ejemplos/arquitectura/core/application/usecase/AplicacionConPasswordEncoder.java`,
  siguiendo la forma de `AplicacionConWeb`. Verificar: `.\gradlew.bat test --tests "*ArquitecturaTest"`
  en verde.
- [x] 5.2 `AGENTS.md`: la frase de *Módulos* que lista lo que hace cumplir `ArquitecturaTest` nombra
  también que el `PasswordEncoder` solo lo usa el adapter del hasher; y la viñeta de los secretos de
  *Configuración y arranque* dice que `BASIC_USERNAME` y `BASIC_PASSWORD` no pueden quedar en blanco.
  `docs/despliegue.md`: las filas de `BASIC_PASSWORD` (`:548`) y `BASIC_USERNAME` (`:578`) dicen que
  en blanco la app no arranca. Verificar: `grep -n "en blanco" AGENTS.md docs/despliegue.md`.
- [x] 5.3 `JwtSecurityIT.noHayUnUsuarioEnMemoriaQueAutentique`: cada aserción lleva un `as(...)` que
  dice por qué no puede haber un bean de ese tipo (sería el autenticador por defecto de cualquier
  cadena que no declare el suyo). Verificar: `.\gradlew.bat test --tests "*JwtSecurityIT"` en verde.
