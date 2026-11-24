# Proposal

Origen: issue **FIN-306** (epic **FIN-6**).

Decisiones de `## Decisiones` de FIN-6 que este change aplica:
- **10-11-2026**: el conteo del límite de intentos de login vive en memoria de la instancia y sin tabla nueva; el límite por par correo e IP (5 fallos en 15 minutos) se mantiene intacto.
- **11-11-2026**: el tope por IP con cualquier correo quedó separado de FIN-291 como FIN-306 para sumarse al límite por par sin reemplazarlo.
- **11-11-2026 (hecho conocido)**: hoy el servicio toma el último valor de `X-Forwarded-For`; con el proxy actual del front en Vercel esa IP es la de salida de Vercel y el ajuste del proxy se pide aparte.

## Why

El límite de FIN-291 (5 fallos en 15 minutos por par correo e IP) no frena a un atacante que prueba una contraseña común contra muchos correos distintos desde una sola IP: cada par cuenta aparte, cada intento consume un BCrypt del servidor y con suficientes correos distintos se llena el tope de entradas del mapa y se descartan los fallos más antiguos de otros pares.

## What Changes

- Se agrega un segundo límite en memoria sobre `POST /api/auth/login` por **IP del cliente** (con cualquier correo): al acumular el máximo configurado de contraseñas fallidas en su ventana (por defecto **30 fallos en 15 minutos**), el siguiente intento desde esa IP recibe el mismo 429 `TOO_MANY_REQUESTS` en `credentials` con `Retry-After` que el límite por par, sin verificar la contraseña ni distinguir cuál de los dos límites se superó.
- El límite por par correo e IP de FIN-291 sigue igual (5 fallos en 15 minutos bloquean el par antes de llegar al tope por IP).
- Un login correcto borra los fallos del par pero **no** borra los fallos acumulados de la IP; solo cuentan los fallos, de modo que varios usuarios legítimos detrás de una misma IP no se bloquean por entrar bien.
- El máximo de fallos por IP y su ventana salen de configuración (`login.intentos.max-fallos-ip` y `login.intentos.ventana-ip`), replicados en `src/test/resources/application.yaml` y en *Configuración local* de `docs/arquitectura.md`.
- Se actualizan `docs/api/auth.md` y la colección `bruno/auth-intentos/` con la verificación del bloqueo por IP.

## Capabilities

### New Capabilities

### Modified Capabilities
- `auth`: agregar el límite de intentos fallidos de login por IP (con cualquier correo) sumado al límite por par correo e IP existente, junto con sus reglas de acierto, vencimiento, memoria acotada y configuración.

## Fuera de alcance

- Ajustar el proxy del front (`api/proxy.mjs`) o la lectura de cabeceras para obtener la IP real del usuario detrás de Vercel. Descartado al proponer: es un hecho conocido del epic FIN-6 (11-11-2026) que corresponde al proxy del front y el usuario lo pide aparte.
- Persistir el conteo en base de datos o compartirlo entre múltiples instancias. Descartado al proponer: la decisión de FIN-6 (10-11-2026) define el conteo en memoria de la instancia y sin tabla nueva.
- Replicar `bruno/auth-intentos/` en `bruno-personal/`. Descartado al proponer: el endpoint `POST /api/auth/login` no cambia ruta, cuerpo ni autenticación, y `bruno-personal/` no contiene pruebas automatizadas de fuerza bruta.

## Impact

- **Código**: `IntentosDeLoginProperties`, `IntentosDeLogin` y `AuthUseCase` en `core/application/`.
- **Configuración**: `src/main/resources/application.yaml` y `src/test/resources/application.yaml`.
- **Tests**: `IntentosDeLoginPropertiesTest`, `IntentosDeLoginTest`, `AuthUseCaseTest` y `CloudRunConfigTest`.
- **API y verificación**: `docs/api/auth.md`, `docs/arquitectura.md` y `bruno/auth-intentos/`.
