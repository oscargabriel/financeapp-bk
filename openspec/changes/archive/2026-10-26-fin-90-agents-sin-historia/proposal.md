# Proposal

Origen: FIN-90, del epic FIN-74 (Calidad y mantenimiento). Viene de la revisión de consumo de
tokens del 14-10-2026 (`revision-flujo-tokens-financeapp-bk.md`, en la raíz `1-finanzas`).

## Why

`AGENTS.md` se carga entero en cada turno de cada sesión, y hoy mide 39.562 caracteres. El
21-09-2026 medía 12,5k. Casi cada tarea le sumó una frase con su clave y el porqué. El costo se
paga en todos los turnos, y las reglas quedan enterradas entre historia que solo hace falta al tocar
un área concreta.

## What Changes

- `AGENTS.md` queda en 20.000 caracteres o menos y solo guarda reglas: qué hacer o no hacer, y lo
  mínimo para aplicarlas. No cita ninguna clave `FA-<n>` ni `FIN-<n>`.
- El detalle y el porqué que salen de `AGENTS.md` van al documento de `docs/` que trata el área,
  con un enlace desde la regla:
  - `docs/arquitectura.md` (nuevo): los módulos y sus puentes, los consumidores del plan, las tres
    cadenas de seguridad, el JWT, el 401, la configuración y el arranque, y las claves de
    `application-local.yaml`.
  - `docs/verificacion.md` (nuevo): `verificar-bruno.ps1` (puerto, stubs, códigos de salida, los
    chequeos SQL) y cómo correr `bru` suelto.
  - `docs/database/modelo-datos.md`: los datos locales (qué usuario es de cada lado, qué carpetas de
    `bruno/` exigen la recarga, la lista de admitidos, la demo, el fixture sin uso).
  - `docs/despliegue.md`: lo que falta ahí sobre la imagen (`.dockerignore` como lista de lo
    permitido, la imagen de Microsoft) y la referencia del escalado a `AGENTS.md`.
- Regla nueva, en `AGENTS.md` (*Flujo de trabajo*) y en las reglas de `design` de
  `openspec/config.yaml`: «un change no agrega historia a `AGENTS.md`: la regla va ahí y el porqué en
  su `design.md`».
- El `context` de `openspec/config.yaml` dice que `AGENTS.md` tiene las reglas y que el detalle está
  en `docs/`, enlazado desde ellas.
- `design.md` lleva el inventario de las reglas de `AGENTS.md`, antes y después: ninguna se pierde.

Decisiones del epic FIN-74 que aplica:

- «`AGENTS.md` guarda reglas, no historia: un change no le agrega claves ni el porqué, que va en su
  `design.md`» (14-10-2026). Es la regla que este change escribe.
- «La configuración de agentes de los dos repos (`.claude/`, `AGENTS.md`, `openspec/config.yaml`,
  `.mcp.json`) se mantiene desde la raíz» (14-10-2026). FIN-90 está en el flujo del epic como tarea
  del back, así que aquí se hace la parte de este repo. Llevar la misma regla al `config.yaml` del
  front es trabajo de la raíz.
- La regla de un port y un use case por controller (16-10-2026), que FIN-126 dejó en `AGENTS.md`,
  se conserva entera, sin la clave.

## Fuera de alcance

- El `AGENTS.md` y el `openspec/config.yaml` de `financeapp-fr`: los cambia la raíz.
- Las reglas que el epic decidió el 26-10-2026 y todavía no están en `AGENTS.md` (nombres del back,
  ArchUnit, errores del dominio sin HTTP): las llevan la configuración de agentes y sus tareas
  (FIN-181, FIN-185). Este change no agrega reglas fuera de la del criterio 4.
- `.claude/rules/claude-code.md` y los skills: no se cargan con `AGENTS.md`, y la tarea no los
  nombra.
- Cambiar una regla. Si al moverla se ve que una está vieja o mal, se anota como issue nuevo y se
  conserva como está.
- Las claves `FA-<n>` y `FIN-<n>` del código, de `docs/` y de los changes archivados.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna. El change solo reorganiza documentación, así que lleva `skip_specs: true`.

## Impact

- `AGENTS.md`: reescrito, más corto.
- `docs/arquitectura.md` y `docs/verificacion.md`: nuevos.
- `docs/database/modelo-datos.md` y `docs/despliegue.md`: secciones agregadas o completadas.
- `openspec/config.yaml`: `context` y una regla de `design`.
- Sin cambios de código, del API ni de la base. `gradlew build` tiene que seguir en verde: no hay
  test que lea esos archivos, y la corrida lo confirma.
