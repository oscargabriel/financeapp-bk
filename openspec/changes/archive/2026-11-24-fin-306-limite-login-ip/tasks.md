# Tasks

## 1. Configuración del límite por IP

Arrastra: `IntentosDeLoginProperties`, usado en 4 archivos (`IntentosDeLoginProperties.java`, `IntentosDeLogin.java`, `IntentosDeLoginPropertiesTest.java`, `IntentosDeLoginTest.java`).

- [x] 1.1 Ampliar `IntentosDeLoginProperties` (`src/main/java/com/oscargabriel/financeapp/core/application/config/IntentosDeLoginProperties.java`) con `@Positive int maxFallosIp` y `@NotNull @DurationMin(nanos = 1) Duration ventanaIp`, y ajustar el constructor en `IntentosDeLoginTest` (`src/test/java/com/oscargabriel/financeapp/core/application/usecase/IntentosDeLoginTest.java`). Verificar con `IntentosDeLoginPropertiesTest` (`conLosValoresPorDefectoDeCloudRunArranca` y casos inválidos de `max-fallos-ip` <= 0 y `ventana-ip` <= 0 o no duración).
- [x] 1.2 Agregar `login.intentos.max-fallos-ip` (`${LOGIN_INTENTOS_MAX_FALLOS_IP:30}`) y `login.intentos.ventana-ip` (`${LOGIN_INTENTOS_VENTANA_IP:15m}`) en `src/main/resources/application.yaml` y sus equivalentes `30` / `15m` en `src/test/resources/application.yaml`. Verificar con `CloudRunConfigTest` (`elLimiteDeIntentosDeLoginTraeSusDefaultsSinVariable` y `elLimiteDeIntentosDeLoginSeCambiaPorVariable`).
- [x] 1.3 Actualizar la sección *Configuración local* de `docs/arquitectura.md` con `login.intentos.max-fallos-ip` y `login.intentos.ventana-ip` y su descripción. Verificar leyendo el bloque actualizado en `docs/arquitectura.md`.

## 2. Conteo por IP en `IntentosDeLogin` y `AuthUseCase`

Skills: `java-architect`
Arrastra: `IntentosDeLogin`, usado en 4 archivos (`IntentosDeLogin.java`, `AuthUseCase.java`, `IntentosDeLoginTest.java`, `AuthUseCaseTest.java`).

- [x] 2.1 Refactorizar `IntentosDeLogin` (`src/main/java/com/oscargabriel/financeapp/core/application/usecase/IntentosDeLogin.java`) para mantener dos instancias de una clase interna `ConteoAcotado` (`pares` por SHA-256 de `correo + 0 + ip` con `maxFallos`/`ventana`/`maxEntradas`, e `ips` por SHA-256 de `ip` con `maxFallosIp`/`ventanaIp`/`maxEntradas`): implementar `reservar(correo, ip)` con comprobación previa `ips.esperaActual` (sin ensuciar `pares` cuando la IP ya está bloqueada y devolviendo el máximo de espera), reserva en `pares` y reserva en `ips` con rollback en `pares` si `ips` bloquea; actualizar `acierto(correo, ip, intento)` para borrar `pares` y solo devolver `intento` en `ips`; y actualizar `devolver(correo, ip, intento)` para devolver `intento` en ambos conteos. Verificar con `IntentosDeLoginTest`: bloqueo por IP con correos distintos, límite del par actuando antes que el de la IP sin bloquear otros correos, acierto que borra el par pero conserva los fallos de la IP, múltiples logins correctos desde la misma IP sin bloquear, devolución por error/cancelación en ambos conteos, vencimiento sin alargar al insistir, concurrencia simultánea desde la misma IP, tope de memoria en `ips` (primero vencidas, luego la más antigua) y no ensuciar `pares` cuando la IP ya está bloqueada.
- [x] 2.2 Actualizar `AuthUseCase.login` (`src/main/java/com/oscargabriel/financeapp/core/application/usecase/AuthUseCase.java`) para invocar `intentos.acierto(email, ip, reserva.intento())` al abrir sesión, manteniendo el 429 `TOO_MANY_REQUESTS` en `credentials` sin distinguir origen ni verificar contraseña. Verificar con `AuthUseCaseTest` (adaptar las verificaciones de `acierto` y cubrir el rechazo 429 sin llamar al hasher ni abrir sesión).

## 3. Contrato del API y verificación en Bruno

Skills: `bruno-cli`

- [x] 3.1 Escribir `bruno/auth-intentos/bloqueado-por-ip.yml` (seq 8) usando una IP sintética única por corrida en `X-Forwarded-For` que en `before-request` envía 30 intentos fallidos con correos distintos (verificando 401 en cada uno) y en el request principal verifica 429 `TOO_MANY_REQUESTS` en `credentials`, `Retry-After` entero entre 1 y 900 y ausencia de `accessToken`; actualizar la documentación de `bruno/auth-intentos/folder.yml`. (No requiere réplica en `bruno-personal/`: `POST /api/auth/login` no cambia ruta, cuerpo ni autenticación.) Verificar corriendo `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -Objetivo auth-intentos`.
- [x] 3.2 Actualizar `docs/api/auth.md` (bullet del 429 en `POST /api/auth/login` y sección *El límite de intentos del login*) para documentar el límite por IP (30 fallos en 15 minutos con cualquier correo), que un login correcto no borra el conteo de la IP y que el 429 no distingue cuál límite se superó. Verificar contra los escenarios de `specs/auth/spec.md`.

## 4. Verificación final

- [x] 4.1 Correr `.\gradlew.bat build` (suite completa y cobertura de línea >= 85 % y de rama >= 90 %) y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`, ambos en verde, y registrar los conteos reales.
