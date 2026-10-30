Origen: FIN-218, del epic FIN-187 (Idioma: español e inglés). Salió de la revisión de FIN-188 a
FIN-205 del 29-10-2026; el design de FIN-200 dejó el renombre para otra tarea.

## Why

Desde FIN-200 y FIN-201, `TextoDeErrorPort` y `TextoDeErrorMessageSourceAdapter` resuelven también
las claves `asistente.*` y `telegram.*`, que no son errores. El nombre engaña a quien busca dónde se
traducen las respuestas del asistente o los textos del bot, y su Javadoc dice que resuelve «la clave
de un error».

## What Changes

- `TextoDeErrorPort` pasa a `TextoTraducidoPort` y `TextoDeErrorMessageSourceAdapter` a
  `TextoTraducidoMessageSourceAdapter`, con `git mv`; la firma `texto(clave, argumentos, idioma)` no
  cambia.
- Sus usos se actualizan: `WebExceptionHandler` (también su `@Import`), `UnauthenticatedEntryPoint`,
  `SecurityConfig`, `ErrorDetail`, `PendingApprovalController`, `FailedApprovalResponse`,
  `AssistantUseCase`, `AtenderUpdateUseCase`, `ChatDesvinculadoUseCase`, `TextosDelBot`.
- Los tests siguen el nombre: `TextoDeErrorMessageSourceAdapterTest` pasa a
  `TextoTraducidoMessageSourceAdapterTest`, y la guardia `TextosDeErrorTest`, que desde FIN-215
  cubre también `asistente.*` y `telegram.*`, a `TextosTraducidosTest`. `ReglasDeArquitectura`,
  `TextosReales`, `TextosConArgumentosTest` y `AtenderUpdateUseCaseTest` cambian sus referencias.
- Los textos que atan el mecanismo a errores se generalizan: el Javadoc del port y del adaptador,
  el `warn` de clave faltante («Texto sin traducir») y el comentario de `spring.messages` en
  `application.yaml`.
- `docs/arquitectura.md`, sección *Idioma*, nombra el port, el adaptador y la guardia nuevos.

El change no aplica ninguna decisión del epic ni toca sus reglas de idioma: solo cambia nombres.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

Ninguna: es un refactor sin cambio de comportamiento (`skip_specs: true`). Ninguna spec de
`openspec/specs/` nombra el port.

## Fuera de alcance

- Los changes archivados en `openspec/changes/archive/` conservan el nombre viejo: son el registro
  de lo que se decidió con el código de entonces, y reescribirlos lo falsearía. El criterio «ningún
  archivo de código, test ni documentación conserva el nombre viejo» se lee sobre el código vigente,
  `docs/` y `openspec/specs/`.
- `TextosReales` y el campo `textos` de cada clase no cambian: ya no nombran errores.
- Las claves `error.*` y su texto no se tocan.

## Impact

Solo nombres de clases de `compartido/` y sus usos en `core/`, `ia/` y `telegram/`. Sin cambio de
API, base, configuración ni Bruno. `ArquitecturaTest` sigue admitiendo el port en `PERMITIDOS` con
el nombre nuevo.
