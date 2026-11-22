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
