# Design

## Context

`LoggingFilter.filter` se ejecuta antes de las cadenas de seguridad. Deja el `requestId` en los atributos del intercambio, en el MDC inicial y en el contexto de Reactor. `ReactorMdcHook` copia el contexto al MDC al entregar señales, incluido el `onNext` que llega tras `publishOn`.

`UUID.randomUUID()` delega en `SecureRandom`. Con el proveedor `NativePRNG` en Linux, esa ruta puede leer `/dev/urandom` desde el hilo de Netty. La excepción de `BloqueosPermitidos.applyTo` solo oculta el bloqueo durante los tests.

## Goals / Non-Goals

Mantener la correlación actual y el formato UUID v4 con una generación síncrona y no bloqueante antes de la seguridad. El identificador de trazabilidad se usa en los logs y los atributos de la petición.

## Decisions

- Generar el UUID v4 dentro de `LoggingFilter` con dos `long` de `ThreadLocalRandom.current()` y fijar los bits de versión 4 y variante IETF. El generador por hilo evita una fuente compartida de entropía por petición y el proyecto usa la semilla predeterminada de este generador. El identificador se utiliza para correlación de logs. Enviar `UUID.randomUUID()` a `boundedElastic` agregaría un cambio de scheduler a todas las peticiones antes de asignar su identificador. [Documentación de `ThreadLocalRandom` en Java 25](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/ThreadLocalRandom.html).
- Conservar el tramo que coloca el ID en los atributos, el contexto reactivo y el MDC. Para verificar el traspaso al MDC, registrar un mensaje al procesar una señal después de `publishOn(boundedElastic())` y capturar el MDC del evento en el momento de emitirlo.

## Risks / Trade-offs

Windows no reproduce la lectura bloqueante del proveedor de Linux. La prueba de regresión ejecuta el filtro en un hilo no bloqueante sin la excepción de BlockHound. Se exige comprobar el fallo previo y la suite corregida en Linux con el JDK del build de la imagen.
