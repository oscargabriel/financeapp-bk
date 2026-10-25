# Setup completo del patrón

## Paso 2 — Setup completo del patrón

Leer los 4 archivos de referencia. Crear los siguientes archivos en un subpaquete dedicado
`infrastructure/config/logging/`:

```
infrastructure/config/logging/
├── LoggingFilter.java      ← genera UUID y lo escribe en MDC + Reactor Context
├── ReactorMdcHook.java     ← propaga el MDC entre hilos del scheduler
└── WebConfig.java          ← bean requestLogger
```

Agrupar los tres componentes del patrón en un subpaquete propio (en lugar de sueltos en
`config/`) separa la trazabilidad de la config de seguridad/WebClient/properties y deja
la responsabilidad de logging localizada y fácil de descubrir.

### 2.1 LoggingFilter.java

Lee `references/logging-filter.md` para el código exacto. Puntos clave:
- Implementa `WebFilter` con `@Component`
- Genera `UUID.randomUUID().toString()` por petición
- Pone el `requestId` en `exchange.getAttributes()` (acceso imperativo) y en el Reactor Context via `.contextWrite()` (acceso reactivo)
- `doFinally` limpia MDC al terminar la petición

### 2.2 ReactorMdcHook.java

Lee `references/reactor-mdc-hook.md` para el código exacto. Puntos clave:
- `@PostConstruct` instala el hook con `Hooks.onEachOperator("mdc", ...)`
- `MdcSubscriber` copia el Context de Reactor al MDC en `onSubscribe`, `onNext`, `onError`, `onComplete`
- Bloque `finally` en cada evento para evitar leaks entre hilos
- `currentContext()` delega al suscriptor real para mantener la cadena de contexto

### 2.3 WebConfig.java (bean requestLogger)

Lee `references/web-config-logger.md` para el código exacto. Puntos clave:
- Bean `WebFilter requestLogger()` con nivel `log.debug`
- Excluye paths con `/status` (configurable)
- Loguea método y URI en entrada, status code y URI en salida

### 2.4 application.properties

Lee `references/properties-config.md`. Puntos clave:
- Patrón de consola con `[%X{requestId}]` para extraer el valor del MDC
- Niveles por paquete: root, springframework, mongodb driver, paquete de la app

---
