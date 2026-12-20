# Tasks

## 1. Cabeceras defensivas y filtrado de orígenes CORS en `SecurityConfig`

Skills: `java-security`

- [x] 1.1 Filtrar entradas vacías o en blanco tras `split(",")` y `trim()` en `SecurityConfig.corsConfigurationSource()` (`src/main/java/com/oscargabriel/financeapp/compartido/infrastructure/config/SecurityConfig.java`). Verificación: tests en `SecurityConfigTest` (`src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/config/SecurityConfigTest.java`) que prueben listas con entradas en blanco y cadenas solo de comas/espacios, junto a los casos existentes de `*` y lista explícita.
- [x] 1.2 (Riesgo: seguridad HTTP) Configurar en `SecurityConfig.comun(ServerHttpSecurity)` (`src/main/java/com/oscargabriel/financeapp/compartido/infrastructure/config/SecurityConfig.java`) `.headers(...)` con `Content-Security-Policy` (`default-src 'none'; frame-ancestors 'none'`), `Referrer-Policy` (`NO_REFERRER`) y `HSTS` (`maxAge(Duration.ofDays(365)).includeSubdomains(true)`). Verificación: tests en `JwtSecurityIT` (`src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/adapter/in/web/JwtSecurityIT.java`) comprobando `Content-Security-Policy` y `Referrer-Policy` en las tres cadenas (JWT, Basic y Telegram), ausencia de `Strict-Transport-Security` en HTTP plano, y `Strict-Transport-Security: max-age=31536000 ; includeSubDomains` en peticiones HTTPS vía `WebTestClient.bindToApplicationContext(contexto)` con `baseUrl("https://api.example.com")`.

## 2. Truststore de distroless y `DB_SSL_MODE:verify-full` por defecto

- [x] 2.1 (Riesgo: conectividad TLS con Neon en Cloud Run) Verificar contra la imagen `mcr.microsoft.com/openjdk/jdk:25-distroless` (`deployment/Dockerfile`) que su `cacerts` incluye la CA raíz de Neon (`ISRG Root X1` / Let's Encrypt) ejecutando `docker run --rm --entrypoint keytool mcr.microsoft.com/openjdk/jdk:25-distroless -list -cacerts -storepass changeit 2>&1 | Select-String -Pattern "isrg"`. Si Docker no está disponible o la CA falta, detenerse antes de editar `application.yaml`.
- [x] 2.2 (Riesgo: conectividad TLS con Neon en Cloud Run) Comprobado 2.1, cambiar `?sslMode=${DB_SSL_MODE:require}` a `?sslMode=${DB_SSL_MODE:verify-full}` y actualizar el comentario en `src/main/resources/application.yaml` y la mención en `docs/arquitectura.md` (sección de configuración). Verificación: `CloudRunConfigTest` (`src/test/java/com/oscargabriel/financeapp/compartido/infrastructure/config/CloudRunConfigTest.java`), actualizando `laUrlExigeTlsPorDefecto` para exigir `?sslMode=verify-full` y `elModoTlsSePuedeCambiarPorVariable` para comprobar sobrescritura con `require`.

## 3. Verificación completa

- [x] 3.1 Correr la verificación completa (`.\gradlew.bat build` y `bru run . -r --env local` vía `verificar-bruno.ps1 -RecargarDatos`, usando la skill `verificar`) y reportar conteos reales en verde.
