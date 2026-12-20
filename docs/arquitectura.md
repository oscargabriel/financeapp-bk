# Arquitectura

Las reglas de arquitectura están en [`AGENTS.md`](../AGENTS.md#arquitectura); aquí el detalle y el
porqué de las que lo necesitan.

## Módulos y puentes

Los módulos son paquetes bajo `src/main/java/com/oscargabriel/financeapp/` (FA-148, FA-149). Un
módulo de negocio no importa nada de otro: lo que `ia` necesita del core lo declara como puerto de
salida propio, y el adaptador que lo cumple llamando a un puerto de entrada del core vive en
`puente/`.

Qué conecta cada puente:

- **`telegram` con `ia` y con el core** (FIN-61). El bot llega igual a `ia` y al core: `telegram`
  declara sus puertos (`AsistenteDelBotPort`, `GruposDelBotPort`) y los cumplen adapters de
  `puente/`.
- **El core con `telegram`** (FIN-148). El core avisa al bot de un chat desvinculado por su propio
  puerto de salida, `TelegramUnlinkPort`, que un adapter de `puente/` cumple con un puerto de
  entrada de `telegram`.
- **`ia` con el core.** Lo que el asistente necesita del core lo declara `ia` como puerto de salida
  y lo cumple un adapter de `puente/`.
- **`reportes` con el core** (FIN-209). `reportes` declara `DatosDelResumenPort` y lo cumple
  `DatosDelResumenAdapter` en `puente/`, que pide el reporte de movimientos del core (ingresos y
  gastos, sin los programados que el propio reporte marca) y la zona del usuario. Los totales y el
  texto del PDF los decide `reportes`; el puente solo traduce.

FA-148 la hacía cumplir con subproyectos de Gradle y FA-149 la dejó como convención; desde FIN-185
la verifica `ArquitecturaTest` (ArchUnit) dentro de la suite. Un import de `core` o de `ia` dentro
de `telegram`, o entre `core` e `ia`, hace fallar el build. Los puentes solo traducen; si uno empieza a decidir algo, esa regla es de un
módulo.

## El plan

El plan efectivo de un usuario (`FREE`, `COURTESY` o `PAID`) lo resuelve solo `ResolvePlanPort` del
core (FIN-31, FIN-176): lee el plan guardado en `finance.users` con su fecha de fin, y el pago de la
etapa 2 escribirá ese mismo campo. Ningún módulo copia la regla en SQL ni la calcula por su cuenta,
como sí pasa a propósito con las lecturas de `ia`.

Quién lo consume hoy:

- El perfil, las afiliaciones, el alta con partes y los pendientes compartidos (FIN-170). El 403 de
  esos tres sale de `AccesoTotal`, en `core/application/usecase`.
- El bot de Telegram, con `PlanDelBotPort`, que cumple `PlanDelBotAdapter` en `puente/` llamando a
  `ResolvePlanPort` (FIN-171): un chat vinculado a un usuario gratis no recibe respuesta y un gratis
  no vincula el chat.

Cuando `ia` necesite el plan, lo pide igual, con un puerto de salida propio que cumple un adaptador
de `puente/`.

## El 401

El 401 de las cadenas de seguridad se resuelve dentro del filtro, antes de que exista una excepción
que el handler global pueda ver, así que su cuerpo lo escribe `UnauthenticatedEntryPoint`. Si cambia
el formato de error, hay que tocar `WebExceptionHandler` y `UnauthenticatedEntryPoint`.

Ese 401 no dice nunca por qué falló la autenticación: el motivo va al log. `WWW-Authenticate` sale
como el esquema pelado —`Basic`, `Bearer` o `Telegram` según la cadena, sin `realm`— porque el
entry point de Spring publicaría ahí el detalle técnico como `error_description`. El esquema es un
parámetro del constructor y `SecurityConfig` crea una instancia por cadena, por eso la clase no es
un `@Component`.

Lo que ve el cliente está en [`docs/api/generalidades.md`](api/generalidades.md#el-401).

## Multipart

Un cuerpo `multipart/form-data`, como el del asistente con un archivo (FIN-57), se recibe como
`Flux<PartEvent>`, porque el lector de `FilePart` escribe en disco las partes grandes, y ese flujo no
pasa por `@Valid`. Las reglas de formato las aplica un lector propio en `adapter/in/web`
(`LectorDeMensajeMultipart`) mientras lee las partes, y lanza `DomainException` (categoría `INVALID_INPUT`) con el campo de
cada parte. Lo que necesita la base sigue en el caso de uso.

## Seguridad

`SecurityConfig` expone tres `SecurityWebFilterChain`, y ninguna ruta es pública:

| Orden | Rutas | Autenticación |
|---|---|---|
| `@Order(0)` | `securityMatcher` con `POST /auth/register`, `/auth/login`, `/auth/refresh` y `/auth/logout` (FIN-47), `/auth/google/register` y `/auth/google/login` (FIN-52) y `GET /status` | `httpBasic` con `AutenticacionBasic`: el usuario y la clave de la credencial compartida se comparan en tiempo constante, sin usuario en memoria ni BCrypt |
| `@Order(1)` | Solo `POST /telegram/webhook` (FIN-89) | La cabecera `X-Telegram-Bot-Api-Secret-Token`, comparada en tiempo constante con el secreto del webhook (`AutenticacionDelWebhook`) |
| `@Order(2)` | Todo lo demás | `oauth2ResourceServer().jwt()`, con el Basic deshabilitado; por eso va última |

CSRF, CORS y `formLogin` salen del método `comun(...)`, para que las tres no se separen con el
tiempo. Las reglas se escriben **sin** el prefijo `/api`: el base-path lo quita el `HttpHandler`
antes de que la cadena vea la petición.

Lo que hay que probar al tocar esto no es que cada credencial sirva, sino que las otras **no**: un
Bearer válido contra `/status`, un Basic válido contra una ruta de la API, y cualquiera de los dos,
o el secreto del webhook fuera de él, tienen que dar 401. `JwtSecurityIT` y `TelegramWebhookIT` son
los que avisan si un matcher se corre.

El precio, aceptado en FA-43: ya no hay ruta pública, así que un cliente sin la credencial
compartida no puede ni registrarse, y un frontend de navegador la expone a quien abra las DevTools.

**La clave de firma vive solo en `JwtConfig`**, que expone el `SecretKey` y el `ReactiveJwtDecoder`.
`JwtTokenIssuerAdapter` recibe ese mismo bean: leer el secreto dos veces por separado dejaría emitir
tokens que el propio API no acepta. El decoder valida además expiración y emisor.

**El decoder consulta la base en cada request Bearer** (FIN-47, FIN-286): exige los claims `sv` y
`sid` (la sesión, el `family_id` del refresh con que se emitió el access) y pregunta a
`SesionDelTokenPort` si el usuario sigue activo con esa versión de sesión, que sube con cada cambio
de contraseña, y si a la sesión del token le queda alguna fila de refresh sin revocar, que es lo que
dejan el logout y el reuso de un refresh. Es una sola sentencia, y la misma trae el idioma, la zona
y la moneda base del usuario (`SesionAbierta`), que el decoder escribe como claims `idioma`, `zona`
y `moneda` del `Jwt` y que pisan los que traiga el token. La zona y la moneda llegan a los casos de
uso por el contexto de Reactor: `PreferenciasDelToken`, tras la autenticación de la cadena JWT, deja
un `PreferenciasDeLaPeticion` que se lee solo con `ZonaDelUsuario` y `MonedaBaseDelUsuario`. Esas
dos leen la base, como antes, cuando no hay petición Bearer (Telegram, el asistente) o el caso de
uso trabaja para otro usuario; un caso de uso nuevo que necesite la zona o la moneda base pasa por
ellas, no por `findActiveProfile` ni `findBaseCurrency`. Dentro de la misma petición que cambia la
zona o la moneda base, quien las pida después ve las anteriores: el contexto manda sobre la base. El
puerto vive en `compartido` porque el
decoder es de todos los módulos, y lo implementa `core` (`SesionDelTokenR2dbcAdapter`), dueño de
`users`: `core` puede importar `compartido`, al revés no. Por eso los slices que importan
`JwtConfig` y los `*IT` que firman con `TokenMother` importan `SesionSiempreAbierta`; sin ella, el
contexto no tiene el puerto o el IT intentaría consultar la base.

## Idioma

La app habla español e inglés (`Language`: `ES`, `EN`). Qué ve el cliente, por ruta, está en
[El idioma de `description`](api/generalidades.md#el-idioma-de-description); aquí, cómo se decide y
dónde hay que tocar para agregar uno.

### El idioma de la petición

`IdiomaDeLaPeticion` es el `LocaleContextResolver` de WebFlux y `IdiomaConfig` lo registra con el
nombre de bean que busca `WebHttpHandlerBuilder` (FIN-189). El orden es: el atributo
`IdiomaDeLaPeticion.ATRIBUTO` del exchange, si vale `es` o `en`; si no, `Accept-Language` reducido a
esos dos con `Locale.lookupTag`; y si falta, está mal formado o no pide ninguno de los dos, `es`.

El atributo lo pone `IdiomaDelToken`, un filtro que `SecurityConfig` mete justo después de la
autenticación de la cadena JWT. Lo copia del claim `idioma` que el decoder de `JwtConfig` escribe con
el valor de la base y que pisa el que traiga el token: un cliente no elige su idioma en el token, y un
`PATCH /users/me/preferences` rige desde la siguiente petición. Va como atributo y no se lee del principal porque
`WebExceptionHandler` ve los atributos del exchange y no el principal.

Por eso las otras dos cadenas no tienen atributo: Basic (`/auth/*`, `/status`) y el webhook de
Telegram resuelven solo por `Accept-Language`. El alta guarda ese mismo idioma con `IdiomaPreferido`
(en `core`), que reusa `IdiomaDeLaPeticion.codigoDe`.

### El asistente y el bot no usan ese resolver

El asistente lee el idioma guardado con su propio `LanguageQueryPort`
(`AsistenteIdiomaR2dbcAdapter`; `es` si no hay fila): `Accept-Language` no lo cambia (FIN-200). El
modelo nunca redacta el `message`: devuelve una `AssistantDecision` y el back arma el texto con claves
`asistente.*`. Por eso `asistente/instrucciones.txt` sigue en español y un idioma nuevo no lo toca.

El bot usa el idioma del usuario vinculado; mientras el chat no está vinculado, el `language_code` de
Telegram: inglés si empieza por `en`, si no español (`EventoDeTelegram.idiomaDeTelegram`, FIN-201).

### Dos vías para el texto

**Vía 1: claves en `messages*.properties`, resueltas en el borde** (FIN-189). Son los errores
(`error.*`), el asistente (`asistente.*`) y el bot (`telegram.*`). El dominio lanza la clave con sus
argumentos y no arma frases. La resuelven `WebExceptionHandler` y `UnauthenticatedEntryPoint` con el
`Locale` de la petición, y `AssistantUseCase` y `TextosDelBot` con el del usuario, todos por
`TextoTraducidoPort`, que cumple `TextoTraducidoMessageSourceAdapter` sobre el `MessageSource` de Spring.

- `spring.messages.fallback-to-system-locale: false` hace que `es` caiga en `messages.properties` y no
  en el idioma de la máquina que corre la JVM.
- Una clave que no existe sale tal cual y deja un `warn`: el handler nunca falla por un texto.
- El adapter precarga los dos bundles en `@PostConstruct`: la primera lectura de un bundle va al disco
  y en el event loop la corta BlockHound.
- `TextosTraducidosTest` es la guardia (FIN-189, FIN-215): mismas claves y mismos `{n}` en los dos
  archivos, ningún texto vacío, toda clave del código existe, ninguna clave que no sea de error queda
  sin uso, y ningún literal en constraints ni validadores.

**Vía 2: `switch` sin `default` en los catálogos** (FIN-191).
`CatalogItemResponse.from(AccountType, Language)` y `from(TransactionType, Language)` (un `switch` por
idioma y dentro otro por tipo) y `CurrencyResponse.from(Currency, Language)` (en `ES` el `name`
guardado; en `EN` el mapa `NOMBRES_EN`, y si la moneda no está, el `name` guardado), todos en
`core/infrastructure/adapter/in/web/dto/`. Un tipo o un idioma nuevo no compila hasta tener su texto,
mientras que una clave `catalogo.*` faltante saldría como la clave y pediría un test que recorra los
enums contra los dos archivos; para nueve tipos y nueve monedas el `switch` es más corto. Es
presentación, así que vive en la capa web, sin puerto ni caso de uso (el porqué está en el
`design.md` de FIN-191).

### Los datos no se traducen

Descripciones de movimientos, nombres de cuentas y categorías salen tal como están (FIN-188). La
semilla de categorías tiene una fila por idioma en `finance.default_categories` (`language`) y el
alta copia la del idioma del usuario.

La excepción son las dos categorías de respaldo (`is_fallback`, una por tipo). Al cambiar el idioma,
`UserUseCase` pide `updateProfile(perfil, true)` y `UserR2dbcAdapter.renombrarRespaldo` les da, en la
misma transacción, el nombre de la de su tipo en la semilla del idioma nuevo. La que chocaría con otra
categoría viva del usuario conserva el suyo.

### Agregar un idioma

Hay dos listas. La primera la señalan el compilador o la suite:

- La constante en `Language`: rompe la compilación de los tres `switch` de la vía 2, y `NOMBRES_EN`
  necesita su par.
- `messages_<xx>.properties` con todas las claves, más su comparación en `TextosTraducidosTest`, que hoy
  solo compara `es` con `en`.

La segunda **cae en español sin avisar**:

- `IdiomaDeLaPeticion.ADMITIDOS`.
- `Formatos.IDIOMA`, la regex que valida el idioma del `PATCH /users/me/preferences`.
- `idiomaDe` y `precargar` de `TextoTraducidoMessageSourceAdapter`.
- `NumberFormat.forLanguage`, que da el formato de números inicial de un alta, y el `Locale` del
  rótulo de mes de `TextosDelResumen` (`"en".equals(...) ? Locale.US : COLOMBIA`). `AssistantUseCase`
  y `TextosDelBot` ya no lo tienen: leen los formatos del perfil (FIN-236).
- La regla del `language_code` de `EventoDeTelegram`.
- En la base, los `CHECK` `ck_users_language` y `ck_default_categories_language`, y la semilla de
  categorías en el idioma nuevo (`schema.sql`, `seed.sql` y su `update/`).
- El contrato de `docs/api/`.

El coste: la vía 1 es traducir un archivo; la vía 2 son unas líneas que el compilador pide; lo caro
es la segunda lista, que nadie avisa.

## Configuración

`application.yaml` es la configuración de Cloud Run: la imagen solo lleva ese archivo y el servicio
completa el resto con variables y Secret Manager. El puerto es `PORT`, que inyecta Cloud Run, antes
que `SERVER_PORT`; `sslMode=verify-full` porque Neon exige TLS; y el pool está dimensionado para Neon
(ver [Escalado](despliegue.md#escalado)).

Se leen sin **default** los secretos y `CORS_ALLOWED_ORIGINS`: un despliegue sin `DB_USERNAME` /
`DB_PASSWORD` / `JWT_SECRET` / `BASIC_USERNAME` / `BASIC_PASSWORD` / `CORS_ALLOWED_ORIGINS` /
`GEMINI_API_KEY` / `GEMINI_MODEL` / `GOOGLE_CLIENT_ID` / `TELEGRAM_BOT_TOKEN` /
`TELEGRAM_WEBHOOK_SECRET` falla al arrancar en vez de levantar con valores implícitos.

- `TELEGRAM_WEBHOOK_SECRET` además tiene que tener entre 32 y 256 caracteres de `A-Za-z0-9_-`:
  `SecurityConfig` lo comprueba al construir la cadena del webhook.
- `JWT_SECRET` además tiene que medir 32 bytes o más: `JwtConfig` lo comprueba al construir la
  clave, porque HS256 no firma con menos y el fallo aparecería en el primer login en vez de en el
  arranque.
- Un placeholder nuevo sin default se agrega también como `-D` al `RUN` de entrenamiento de
  `deployment/Dockerfile`, o el `docker build` falla (FIN-20).
- `DB_USERNAME` y `DB_PASSWORD` los enlaza el binder de Boot, que deja pasar el placeholder sin
  resolver como texto literal. Lo que los hace fallar en el acto, como a los demás, es
  `R2dbcCredentialsCheck`, que los vuelve a pedir con `@Value` (FA-53): no lo borres por parecer
  vacío.

El esquema `finance` lo fija `R2dbcSearchPathConfig`, no la URL. Neon ignora `?schema=` y el
parámetro de arranque `search_path`; solo respeta `options=-c search_path=...`. Como el driver no
puede expresar `-c k=v` en la URL, un `ConnectionFactoryOptionsBuilderCustomizer` lo manda como
opción. Ese bean **reemplaza el mapa de opciones completo**: cualquier otra opción de arranque de
Postgres va ahí, no en la URL, o se pierde. La misma opción `options` lleva también
`statement_timeout` (`db.statement-timeout`, 30 s por defecto), por la misma razón: Neon descarta el
parámetro de arranque del driver. El porqué está en
[`modelo-datos.md`](database/modelo-datos.md#configuración-de-la-aplicación).

`application-prod.yaml` tampoco se versiona y **Cloud Run nunca lo lee**: es una copia de
`application-local.yaml` que solo cambia la conexión R2DBC a Neon (y el pool, con el idle por debajo
de la suspensión), para levantar la app en local contra la base real con
`SPRING_PROFILES_ACTIVE=prod`. Una clave nueva en el local hay que copiarla también ahí.

`spring.profiles.active` vale `${SPRING_PROFILES_ACTIVE}`, **sin default**: sin la variable la app no
arranca, porque Boot rechaza el placeholder sin resolver como nombre de perfil. En local (bootRun,
IDE, `java -jar`) hay que definir `SPRING_PROFILES_ACTIVE=local`. La imagen de
`deployment/Dockerfile` ya trae `prod`, y `CloudRunConfigTest` comprueba que la clave no tenga
default.

`DatabaseStartupCheck` hace `SELECT 1` antes de que Netty abra el puerto y aborta el contexto si la
base no responde. Está apagado en la suite (`startup.db-check.enabled: false`), así que ni Gradle ni
Bruno lo ejercitan: al tocarlo, o tocar `PostgresHealthCheckAdapter` o las propiedades
`startup.db-check.*`, la verificación es el procedimiento manual de
[`verificaciones-manuales.md`](verificaciones-manuales.md), que cubre los dos caminos.

El bean `Clock` (`ClockConfig`, zona `app.timezone`) existe para que los casos de uso que dependen de
«hoy» se puedan probar con fecha fija. Se inyecta en vez de llamar a `YearMonth.now()`.

## Configuración local

`src/main/resources/application-local.yaml` no se versiona y tiene las credenciales reales (entre
FA-148 y FA-149 vivió en `app/src/main/resources/`: una copia del repo de esa época hay que devolverla
a mano, junto con `application-prod.yaml`). No hay archivo de ejemplo: se borró el 15-09-2026 porque
se quedaba viejo cada vez que aparecía una clave nueva. Estas son las claves que el perfil local
necesita, y **este bloque es el que hay que actualizar** cuando cambien:

```yaml
spring:
  r2dbc:
    url: r2dbc:postgresql://localhost:5432/financeapp   # sin TLS; el esquema lo pone R2dbcSearchPathConfig
    username: postgres
    password: ...
    pool:
      max-acquire-time: 5s   # tiene default: solo se pone para cambiarlo
      acquire-retry: 0       # sin reintento: el tope es la espera entera; ya está en application.yaml
  security:
    jwt:
      secret: ...        # 32 bytes o más, o el contexto no arranca
      expiration: 1h
    basic:
      username: ...      # credencial compartida de /auth/* y /status
      password: ...      # la misma que BASIC_USERNAME/BASIC_PASSWORD de bruno/.env
db:
  statement-timeout: 30s # tiene default: solo se pone para cambiarlo; 0 apaga el corte
cors:
  allowed-origins: "*"   # el base no trae default: sin esta clave local no arranca
asistente:
  mensajes-por-minuto: 10     # ASISTENTE_MENSAJES_POR_MINUTO, entero positivo
  mensajes-por-24-horas: 200  # ASISTENTE_MENSAJES_POR_24_HORAS, entero positivo
  cupo-max-entradas: 10000    # ASISTENTE_CUPO_MAX_ENTRADAS, entero positivo
  gemini:
    api-key: ...         # sin default; con el stub de verificar-bruno.ps1 vale cualquier texto
    model: ...           # sin default; local y el servicio usan gemini-3.5-flash-lite (FA-100, FIN-164)
google:
  client-id: ...         # sin default (FIN-52); con el stub de verificar-bruno.ps1 vale cualquier texto,
                         # con Google real, el client ID del OAuth Client de Google Cloud Console
telegram:
  bot-token: ...         # sin default (FIN-89); con el stub de verificar-bruno.ps1 vale cualquier texto
  webhook-secret: ...    # sin default; 32 a 256 de A-Za-z0-9_-, el mismo TELEGRAM_WEBHOOK_SECRET de bruno/.env
  enlace:
    bot-username: ...    # sin default (FIN-206); 5 a 32 de A-Za-z0-9_, sin @. Con el stub de verificar-bruno.ps1
                         # vale financeapp_prueba_bot. Va en la url del enlace: https://t.me/<bot>?start=<token>
    vigencia: 10m        # tiene default: solo se pone para cambiarla
login:
  intentos:              # las cinco tienen default en application.yaml: el local solo las pone para cambiarlas
    max-fallos: 5        # fallos del par correo e IP que bloquean el login
    ventana: 15m         # en cuánto tiempo se cuentan, y cuánto dura el bloqueo desde el último fallo
    max-entradas: 10000  # entradas que cada conteo (pares e IPs) recuerda en memoria
    max-fallos-ip: 30    # fallos desde la misma IP (con cualquier correo) que bloquean el login
    ventana-ip: 15m      # ventana del límite por IP, y duración del bloqueo desde el último fallo
```

`login.intentos.max-fallos`, `login.intentos.ventana`, `login.intentos.max-entradas`,
`login.intentos.max-fallos-ip` y `login.intentos.ventana-ip` fijan los límites de intentos del
login (`IntentosDeLogin`). Un valor menor que 1, o una ventana de cero o negativa, impide que la
app arranque. El conteo vive en la memoria de la instancia.
