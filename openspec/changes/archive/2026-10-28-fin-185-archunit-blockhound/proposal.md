# Proposal

FIN-185, del epic FIN-74 (Calidad y mantenimiento).

## Why

Las fronteras del back se cumplen hoy —solo `puente/` cruza entre `core`, `ia` y `telegram`, el
dominio no importa Spring desde FIN-181 y cada controller migrado depende de un port de recurso
desde FIN-131 y FIN-132—, pero nada lo comprueba: un import nuevo compila, pasa la suite y solo lo
detecta una revisión. Tampoco hay nada que avise de una llamada bloqueante en un hilo de Reactor,
que en WebFlux degrada todo el servidor sin romper ningún test.

## What Changes

- Un test de ArchUnit con tres reglas, que pasa con el código actual y falla, probado con clases de
  ejemplo, ante cada violación:
  - `core`, `ia` y `telegram` no se importan entre sí; solo `puente/` los une, y `compartido` no
    importa ninguno de los cuatro (la tabla de módulos de `AGENTS.md`).
  - `domain/` no depende de `org.springframework`; `application/` no depende de
    `org.springframework.http` ni de `org.springframework.web`.
  - Un controller solo tiene como campos puertos de entrada, y uno solo salvo los transversales que
    lista el test (`DescribeSharingPort`). Lo que hoy no es un port (`Clock`, `TextoDeErrorPort`, el
    `int` de `@Value` de `AssistantController`) queda como excepción en el test, con su motivo.
- BlockHound instalado en toda la suite con `blockhound-junit-platform`: una llamada bloqueante en un
  hilo no bloqueante de Reactor lanza `BlockingOperationError` y el test que la provoca falla. Si no
  funciona con JDK 25, se deja fuera y se dice en las notas de implementación de la tarea.
- `TransactionBatchValidator` pasa a `ValidacionDelLote`, con `git mv`, como sus vecinos
  `ReglasDelAlta` y `PartesDelAlta`.
- Dos comentarios que dicen por qué: el `.block()` de `DatabaseStartupCheck` y el máximo de 100 ids
  de `PendingBatchRequest`, que acota los `collectList()`/`collectMap()` en memoria del lote de
  aprobación.

Decisiones del epic que aplica:

- *ArchUnit hace cumplir las fronteras del back. `DescribeSharingPort` es el port transversal que un
  controller puede tener junto al de su recurso* (26-10-2026).
- *Los ports de entrada se agrupan por controller* (16-10-2026): la regla de un port por controller
  es la que el test hace cumplir, con la salvedad de los controllers de un solo port, que ya la
  cumplen.
- *Nombres del back: vocabulario de negocio en español sin sufijo, rol técnico en inglés con
  sufijo* (26-10-2026): el renombre del validador.
- *Los errores del dominio no conocen HTTP* (26-10-2026): la regla de `domain/` sin Spring lo
  protege.

## Fuera de alcance

- Corregir una llamada bloqueante real que BlockHound encuentre en código de producción: se registra
  como issue nuevo (paso 10 de `tareas-jira`) y, mientras, se permite en la integración con su
  motivo.
- Reglas de ArchUnit para nombres de clases, capas de `infrastructure/` o ports de salida (el epic
  deja los ports de salida como están, 16-10-2026).
- Partir `core` en subdominios (fuera de alcance del epic, 26-10-2026).
- Llevar la regla de nombres a `AGENTS.md`: lo hace la configuración de agentes, sin tarea.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: el change no altera comportamiento observable (`skip_specs: true`).

## Impact

- `build.gradle`: tres dependencias de test nuevas (`archunit`, `blockhound`,
  `blockhound-junit-platform`) con versión fija, porque ninguna está en el BOM de Spring Boot 4.1.1,
  y `jvmArgs` del task `test`. Afecta al build de la imagen, que corre `./gradlew build`.
- Tests nuevos: `ArquitecturaTest`, `BlockHoundTest` y las clases de ejemplo de las reglas.
- `core/application/usecase/`: el renombre y su uso en `CreateTransactionsUseCase`.
- Comentarios en `DatabaseStartupCheck` y `PendingBatchRequest`.
- Ningún endpoint, contrato, esquema ni request de `bruno/` cambia.
