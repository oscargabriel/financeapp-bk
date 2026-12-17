# Design

## Context

Ver `proposal.md` para la motivación y el origen (`FIN-318`, epic `FIN-6`). Los cinco cambios endurecen piezas ya existentes de `core/` y `compartido/` sin cambiar el modelo de datos ni introducir dependencias nuevas.

## Goals / Non-Goals

**Goals:**
- Acotar en el boundary (`LoginRequest`) la longitud de `email` y `password` antes de consultar PostgreSQL o invocar BCrypt.
- Sacar `SecureRandom.nextBytes()` del event loop de Reactor desde el propio puerto `RefreshTokenGeneratorPort`.
- Eliminar la carrera de desalojo en `IntentosDeLogin.ConteoAcotado.liberarLugar`.
- Impedir que un access token sobreviva al vencimiento de su sesión en `SesionDelTokenR2dbcAdapter`.
- Endurecer `AutenticacionBasic` ante valores nulos y claves cortas en producción, manteniendo compatible el arranque local.

**Non-Goals:**
- Cambiar la firma de `RefreshTokenGeneratorPort.hash(String)`: SHA-256 en memoria no bloquea.
- Añadir una librería externa de caché (Caffeine, Guava) para `IntentosDeLogin`.
- Exigir 32 bytes a `BASIC_PASSWORD` en perfiles distintos de `prod`.

## Decisions

### 1. `RefreshTokenGeneratorPort.generar()` devuelve `Mono<String>` sobre `boundedElastic`
- **Elegido**: cambiar la firma del puerto a `Mono<String> generar()` y ejecutar `SecureRandom.nextBytes()` con `Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())` dentro de `RefreshTokenGeneratorAdapter`, exactamente como `BCryptPasswordHasherAdapter`. Así `AperturaDeSesion`, `AuthUseCase` y `UserUseCase` consumen el `Mono` sin preocuparse por schedulers, y `UserUseCase` elimina el `Mono.fromSupplier(generador::generar).subscribeOn(Schedulers.boundedElastic())` redundante.
- **Descartado**: mantener `String generar()` y envolver cada llamada con `subscribeOn` en `AperturaDeSesion` y `AuthUseCase`. Repite la responsabilidad en cada llamador y deja abierta la puerta a que el siguiente llamador vuelva a invocarlo en el event loop.

### 2. Reintento en `ConteoAcotado.liberarLugar` en lugar de bloquear lecturas o añadir Caffeine
- **Elegido**: mantener `ConcurrentHashMap` con `synchronized (altas)` solo para inserciones de claves nuevas, y en `liberarLugar(Instant ahora)` reemplazar el único `if (entradas.size() >= maxEntradas)` por un `while (entradas.size() >= maxEntradas)` que busca la entrada con `ultimo()` más antiguo e intenta `entradas.remove(k, v)` (saliendo si el mapa queda vacío). Si otro hilo actualizó la víctima en `computeIfPresent` justo antes del `remove(k, v)`, el `remove` devuelve `false`, la víctima ya tiene `ultimo() == ahora` y la siguiente iteración elige el nuevo mínimo hasta liberar un hueco. Como ninguna inserción ocurre fuera de `synchronized (altas)`, `entradas.size()` no puede crecer por otros hilos dentro del candado.
- **Descartado**:
  - Sincronizar también el camino rápido `computeIfPresent` con `altas`: serializaría todos los intentos sobre claves existentes bajo carga.
  - Sustituir `ConteoAcotado` por Caffeine: introduce una dependencia nueva y su política de evicción es aproximada (W-TinyLFU), por lo que no cumple la regla de `auth/spec.md` de descartar primero vencidos y luego el fallo más antiguo de forma determinista.

### 3. Mínimo de 32 bytes de `BASIC_PASSWORD` solo con perfil `prod` activo
- **Elegido**: `SecurityConfig.basicSecurityFilterChain` recibe `Environment` y pasa `entorno.acceptsProfiles(Profiles.of("prod"))` a `AutenticacionBasic.autenticador(usuario, clave, exigirClaveLarga)`. Solo cuando es `true`, valida `claveEsperada.length >= 32` (en UTF-8), lanzando `IllegalStateException` nombrando `spring.security.basic.password` sin incluir valores. Además, `deployment/Dockerfile` (que entrena el caché AOT con `ENV SPRING_PROFILES_ACTIVE=prod`) actualiza `-DBASIC_PASSWORD` a un valor ficticio de más de 32 bytes, igual que `JWT_SECRET` y `TELEGRAM_WEBHOOK_SECRET`.
- **Descartado**: exigir 32 bytes en todos los perfiles como `JwtConfig`. Rompería los `application-local.yaml` y `bruno/.env` actuales del desarrollador sin aportar beneficio en local, y el criterio de `FIN-318` pide explícitamente la validación «al arrancar en `prod`».
- **Nota sobre `configuracion.md`**: `configuracion.md` prefiere `@Value` sobre `Environment` para leer propiedades; aquí `Environment` se usa solo para `acceptsProfiles(Profiles.of("prod"))` (el idioma estándar de Spring Boot para perfiles activos, que soporta listas y grupos de perfiles), no para leer propiedades.

### 4. Rechazo explícito de `null` en `AutenticacionBasic`
- **Elegido**: comprobar `principal == null || credenciales == null` al inicio de `authenticate(...)` y devolver `Mono.error(new BadCredentialsException("Credencial Basic invalida"))` antes de llamar a `toString().getBytes(UTF_8)`. Evita que `String.valueOf(null)` produzca `"null"` y coincida si alguien configurara `"null"` como usuario o clave.
- **Descartado**: depender solo de que `BasicAuthenticationConverter` nunca construya un token con `null`; el `ReactiveAuthenticationManager` es invocable directamente y debe defender su invariante.

### 5. `LoginRequest` valida longitudes sin imponer `@Pattern` de correo
- **Elegido**: añadir `@Size(max = 255, message = "error.validacion.correo-formato")` a `email` y `@MaxBytesUtf8(value = 72, message = "error.validacion.clave-maximo-72-bytes")` a `password` en `LoginRequest`, reutilizando los mensajes ya existentes en `messages.properties` y `messages_en.properties`.
- **Descartado**: añadir `@Pattern(regexp = Formatos.EMAIL)` en `LoginRequest`. No está en el contrato de `FIN-318` y cambiaría un 401 genérico a 400 para cadenas cortas sin `@`.

### 6. `AND r.expires_at > NOW()` en `SesionDelTokenR2dbcAdapter`
- **Elegido**: agregar `AND r.expires_at > NOW()` a la subconsulta `EXISTS` de `SESION_ABIERTA`. Usa el mismo reloj del servidor PostgreSQL que `expires_at` y no requiere nuevos índices (el índice existente sobre `refresh_tokens` ya cubre la búsqueda por `family_id`/`user_id`).
- **Descartado**: pasar `Instant` desde `Clock` como parámetro `:ahora`. El resto de consultas del repo sobre `refresh_tokens` que no pasan `Instant` o que consultan vigencia usan el reloj de la base o el parámetro solo cuando el caso de uso ya trae `ahora`; en el decoder JWT no hay `Clock` inyectado y el criterio nombra literalmente `AND r.expires_at > NOW()`.

## Risks / Trade-offs

- **[Riesgo] `deployment/Dockerfile` falla en Cloud Build si `-DBASIC_PASSWORD` sigue corto** → Se actualiza `-DBASIC_PASSWORD` en el `RUN` de entrenamiento AOT de `deployment/Dockerfile` en el mismo change y se documenta el requisito de 32 bytes en `docs/despliegue.md` y `.claude/rules/configuracion.md` / `.agents/rules/configuracion.md`.
- **[Riesgo] `BASIC_PASSWORD` actual en Cloud Run** → En producción (Cloud Run / Secret Manager) la clave debe medir al menos 32 bytes antes de promover a `main`; si fuera menor, la revisión nueva no arrancaría y Cloud Run mantendría sirviendo la revisión anterior (rollback automático de tráfico).
- **[Trade-off] Verificación de `AND r.expires_at > NOW()`** → `SesionDelTokenR2dbcAdapter` no tiene test JUnit (por regla de `AGENTS.md`, los `*R2dbcAdapter` se verifican contra Postgres real en `bruno/`). En `bruno/auth/` los requests existentes siguen validando sesiones activas y revocadas; para probar un access token de sesión vencida contra la app real sin esperar 24 h se requeriría firmar un JWT con el `family_id` de `refresh-vencido-de-pruebas-fin47`, algo que `bruno/` no puede hacer porque no conoce `JWT_SECRET`. Se verifica que el SQL compila y pasa toda la suite de `bruno/auth/` (sesiones activas, logout, reuso y refresh vencido) y se revisa la consulta en `SesionDelTokenR2dbcAdapter`.
