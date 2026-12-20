# Design

## Context

Ver `proposal.md` para la motivación y alcance. `SecurityConfig.comun(ServerHttpSecurity)` agrupa
lo común de las tres cadenas (`basicSecurityFilterChain`, `telegramSecurityFilterChain`,
`jwtSecurityFilterChain`). `application.yaml` define la configuración de Cloud Run y
`deployment/Dockerfile` empaqueta la app sobre `mcr.microsoft.com/openjdk/jdk:25-distroless`.

## Goals / Non-Goals

**Goals:**
- Emitir `Content-Security-Policy`, `Referrer-Policy` y `Strict-Transport-Security` desde
  `SecurityConfig.comun()` sin duplicar configuración entre las tres cadenas.
- Evitar entradas vacías en `CorsConfiguration.allowedOrigins` al parsear `cors.allowed-origins`.
- Confirmar antes de editar `application.yaml` que el `cacerts` de
  `mcr.microsoft.com/openjdk/jdk:25-distroless` contiene la CA raíz de Neon y pasar el default a
  `DB_SSL_MODE:verify-full`.

**Non-Goals:**
- Cambiar `CORS_ALLOWED_ORIGINS` en Cloud Run (FIN-40).
- Activar `server.forward-headers-strategy: framework`.

## Decisions

### 1. Cabeceras defensivas en `SecurityConfig.comun()` sin `forward-headers-strategy`

Se añade `.headers(...)` dentro de `SecurityConfig.comun(ServerHttpSecurity)`:
- `contentSecurityPolicy`: `default-src 'none'; frame-ancestors 'none'` (el API solo devuelve JSON y
  PDF binarios, no sirve HTML ejecutable ni debe embebirse en frames).
- `referrerPolicy`: `ReferrerPolicyServerHttpHeadersWriter.ReferrerPolicy.NO_REFERRER` (estándar
  OWASP A05 del proyecto).
- `hsts`: `maxAge(Duration.ofDays(365)).includeSubdomains(true)`.

**Alternativa descartada:** activar `server.forward-headers-strategy: framework` para que WebFlux
reescriba el esquema a `https` a partir de `X-Forwarded-Proto` detrás de Cloud Run. Se descarta
porque `ForwardedHeaderTransformer` modifica `X-Forwarded-For` y `remoteAddress`, de los que depende
`IpDelCliente` para el límite de intentos de login, y la tarea acota el cambio a
`SecurityConfig.comun()`.

**Cómo se prueba HSTS:** sobre HTTP plano (`http://localhost:<port>`), Spring Security WebFlux no
emite `Strict-Transport-Security` (conforme a RFC 6797). En `JwtSecurityIT` se comprueba:
1. En el servidor real (`http://localhost:<port>`): presencia de `Content-Security-Policy` y
   `Referrer-Policy` en las tres cadenas (JWT, Basic y Telegram) y ausencia de
   `Strict-Transport-Security` en HTTP plano.
2. Contra el mismo `ApplicationContext` con
   `WebTestClient.bindToApplicationContext(contexto).configureClient().baseUrl("https://api.example.com").build()`:
   presencia de `Strict-Transport-Security: max-age=31536000 ; includeSubDomains` en peticiones
   HTTPS.

### 2. Filtrado de orígenes CORS vacíos

En `SecurityConfig.corsConfigurationSource()`, después de `.map(String::trim)` se encadena
`.filter(origen -> !origen.isEmpty())` antes de `.forEach(configuration::addAllowedOrigin)`.

**Alternativa descartada:** fallar al arrancar si hay una entrada vacía. Se descarta porque el
criterio pide filtrar las entradas en blanco tras `split(",")` y porque una coma final accidental en
una variable de entorno no debería tumbar el servicio.

### 3. Verificación previa del truststore en la imagen distroless para `DB_SSL_MODE:verify-full`

Antes de cambiar `application.yaml`, se verifica contra la imagen
`mcr.microsoft.com/openjdk/jdk:25-distroless` (la misma de `deployment/Dockerfile`) que su
`cacerts` incluye las CA raíz que firman los certificados de Neon (`ISRG Root X1` / Let's Encrypt):

```powershell
docker run --rm --entrypoint keytool mcr.microsoft.com/openjdk/jdk:25-distroless -list -cacerts -storepass changeit 2>&1 | Select-String -Pattern "isrg"
```

*(Al proponer, Docker Desktop estaba detenido en la máquina local, por lo que esta comprobación
queda como primera tarea del grupo de `DB_SSL_MODE` antes de editar `application.yaml`.)*

Comprobado el truststore, `src/main/resources/application.yaml` cambia `?sslMode=${DB_SSL_MODE:require}`
a `?sslMode=${DB_SSL_MODE:verify-full}`, junto con el comentario en `application.yaml`, la línea
correspondiente en `docs/arquitectura.md` y las pruebas de `CloudRunConfigTest`.

## Risks / Trade-offs

- **Conectividad TLS en Cloud Run con `verify-full`** → Si Neon cambiara de CA o la imagen base no
  incluyera su raíz, el arranque en Cloud Run fallaría al conectar a la base. Mitigación: comprobar
  el `cacerts` de `mcr.microsoft.com/openjdk/jdk:25-distroless` antes de editar `application.yaml`,
  mantener `DB_SSL_MODE` sobrescribible por variable de entorno (rollback sin redesplegar fijando
  `DB_SSL_MODE=require` en Cloud Run) y validar `GET /api/status` tras el pase a producción.
- **HSTS en respuestas sobre HTTP interno en Cloud Run** → Sin `forward-headers-strategy`,
  `StrictTransportSecurityServerHttpHeadersWriter` solo emite HSTS cuando el request llega con
  esquema `https` a Netty. Queda documentado como fuera de alcance por el impacto en
  `IpDelCliente`.
