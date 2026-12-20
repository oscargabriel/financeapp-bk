# trazabilidad Specification

## Purpose

Permite correlacionar los logs de una petición HTTP cuando su procesamiento cruza hilos.

## Requirements

### Requirement: Identificador de petición sin bloqueo

El backend SHALL generar un `requestId` distinto por petición HTTP en formato UUID v4, sin ejecutar operaciones bloqueantes en el hilo que recibe la petición.

#### Scenario: Peticiones distintas al mismo recurso

- **WHEN** el backend recibe dos peticiones distintas al mismo recurso
- **THEN** asigna a cada una un UUID v4 y ambos identificadores difieren.

#### Scenario: Generación en el event loop de Linux

- **WHEN** el backend genera un `requestId` en el event loop de Netty en Linux
- **THEN** la generación termina sin operaciones bloqueantes y la petición continúa.

### Requirement: Correlación de logs tras un salto de hilo

El backend SHALL incluir el mismo `requestId` en los logs de una petición cuando su procesamiento reactivo cambie de hilo.

#### Scenario: Una señal reactiva se procesa en boundedElastic

- **WHEN** una operación reactiva de la petición registra un mensaje en `boundedElastic`
- **THEN** el log lleva el `requestId` asignado a esa petición.

### Requirement: Propagación al MDC restringida a requestId

El backend SHALL propagar desde el Reactor Context al MDC únicamente la clave `requestId`, ignorando cualquier otra clave presente en el contexto reactivo, y MUST limpiar `requestId` del MDC al terminar cada señal.

#### Scenario: Otras claves del contexto no se copian al MDC

- **WHEN** una cadena reactiva lleva `requestId` y una clave adicional en el Reactor Context y registra un mensaje en otro hilo
- **THEN** el MDC del log contiene `requestId` y no contiene la clave adicional

#### Scenario: El filtro HTTP no deja requestId en el MDC fuera de la cadena reactiva

- **WHEN** el filtro de trazabilidad construye el `Mono` de la petición sin suscribirse todavía o tras completarse la petición
- **THEN** `requestId` no permanece en el MDC del hilo invocador

### Requirement: Logs de petición y respuesta sin query params

El log de depuración de entrada y salida de peticiones HTTP SHALL registrar únicamente el método y la ruta sin query params, manteniendo el `requestId` de la petición en el MDC.

#### Scenario: Petición con parámetros en la query string

- **WHEN** una petición con query params pasa por el filtro de log de peticiones con nivel `DEBUG` habilitado
- **THEN** los mensajes de entrada y salida registran la ruta sin los query params y llevan el `requestId` en el MDC

### Requirement: Saneamiento de saltos de línea en logs de error

El manejador global de errores SHALL reemplazar los caracteres `\r` y `\n` antes de registrar en el log textos derivados de entrada externa.

#### Scenario: Excepción de entrada con saltos de línea en el mensaje

- **WHEN** llega al manejador global una excepción con `\r` o `\n` en su mensaje o razón (como `ServerWebInputException`, `NumberFormatException`, `ResponseStatusException`, `IllegalArgumentException` sin clave conocida o una excepción no manejada)
- **THEN** el mensaje registrado en el log no contiene caracteres `\r` ni `\n`
