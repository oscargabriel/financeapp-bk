# Conocimiento de WebFlux para depurar

## Árbol de clasificación

```
¿Qué muestra la traza o el síntoma?
│
├── "block()/blockFirst()/blockLast() are blocking"
│     └── REACTIVO — llamada bloqueante en un hilo reactivo
│
├── "Assembly trace" / "checkpoint(...)" en la traza
│     └── REACTIVO — problema al ensamblar la cadena de operadores
│
├── Intermitente o dependiente de tiempos
│     └── REACTIVO — backpressure, condición de carrera, publisher caliente/frío
│
├── El Mono/Flux completa pero no pasa nada (ni error ni salida)
│     └── REACTIVO — publisher frío sin suscriptor
│
├── Solo en ciertas rutas o requests
│     └── INTEGRACIÓN — mapeo del controlador, filtro, base-path /api, cadena de seguridad
│
├── Al arrancar / "No qualifying bean" / falla de inyección
│     └── CONFIGURACIÓN — contexto de Spring, bean faltante, perfil equivocado
│
├── Consistente y sin frames de Reactor
│     └── LÓGICA DE NEGOCIO — dominio o caso de uso (Java puro)
│
└── Solo al hablar con la persistencia
      └── PERSISTENCIA — driver reactivo, consulta o límite de transacción
```

## Trampas reactivas

| Síntoma | Causa | Cómo detectarlo |
|---|---|---|
| `IllegalStateException: block()/subscribe() called from within a reactive thread` | Llamada bloqueante dentro de un Mono/Flux | La traza muestra `reactor.core.publisher` antes del `block()` |
| `NullPointerException` dentro de `.map()` | Arriba se emitió `null`, o se usó `empty()` donde iba `error()` | `.log()` antes del `.map()` |
| Faltan campos del MDC o del contexto de seguridad en los logs | El contexto no cruzó los límites reactivos | Comprobar que `ReactorMdcHook` esté registrado al arrancar |
| `ConnectionTimeoutException` bajo carga | Pool de conexiones reactivo agotado | Comparar el tamaño del pool con la concurrencia esperada |
| Un error se traga en silencio | `.onErrorResume()` u `.onErrorReturn()` demasiado amplios | Buscar esos operadores en el camino del pipeline |
| El Flux/Mono nunca corre, sin error | Publisher frío sin suscriptor | Seguir desde la fuente hasta donde debería estar el `subscribe()` |
| Comportamiento distinto por request bajo carga | Estado mutable compartido en un bean u operador | Buscar campos no `final` que se modifican dentro del pipeline |

## Leer una traza reactiva

Las trazas de Reactor están invertidas respecto al Java imperativo:

```
1. ARRIBA          → la excepción real (qué falló)
2. Tu primer frame → dónde aparece en el código del proyecto
                     (saltar los frames reactor.*, spring.*, netty.*)
3. HACIA ABAJO     → la cadena de operadores que llevó al origen
```

Sin trazas de ensamblado la cadena cuesta seguirla. Para activarlas (solo en desarrollo, tienen
costo):

```java
ReactorDebugAgent.init();
```

O acotar con un checkpoint en el operador sospechoso; la etiqueta aparece en la traza:

```java
.checkpoint("cuentas:crear")
```

## Herramientas mínimas de investigación

```java
// 1. Registrar el pipeline en un punto (quitar al terminar)
.log("debug:etiqueta", Level.FINE)

// 2. Acotar dónde ocurre el error
.checkpoint("transacciones:validar-lote")

// 3. Ver qué pasa por el pipeline
.doOnNext(v -> log.debug("valor: {}", v))
.doOnError(e -> log.error("error en este punto", e))
.doOnComplete(() -> log.debug("completó"))

// 4. Confirmar que el contexto se propaga
.contextWrite(ctx -> {
    log.debug("contexto: {}", ctx);
    return ctx;
})
```

Trazas de ensamblado globales (flag de la JVM, solo desarrollo): `-Dreactor.tools.agent=true`.

## Dónde mirar primero según la capa

| Capa | Paquete | Bugs típicos |
|---|---|---|
| Dominio | `domain/` | NPE en el modelo, lógica pura |
| Casos de uso | `application/usecase/` | Encadenado de Mono equivocado, `flatMap` que falta, error mal propagado |
| Adapters de salida | `infrastructure/adapter/out/` | Errores de consulta, mapeo de filas, transacciones |
| Configuración | `infrastructure/config/` | Cableado de beans, propiedades faltantes, pool |
| Entrada web | `infrastructure/adapter/in/web/` | Mapeo de rutas, orden de filtros, parseo del request, `WebExceptionHandler` |

---
