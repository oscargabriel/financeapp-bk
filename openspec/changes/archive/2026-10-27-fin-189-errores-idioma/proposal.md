# Proposal

Origen: FIN-189, del epic FIN-187 (Idioma: español e inglés).

## Why

Cada `description` de error es hoy un literal en español escrito en el código, y el proyecto no tiene
textos por idioma. Con FIN-188 el usuario ya guarda su idioma (`es`/`en`); falta que los errores del
API le lleguen en él, porque el front los muestra tal cual.

## What Changes

- Todos los textos de error del API (`DomainException`, constraints de los DTOs, validadores propios,
  los literales de `WebExceptionHandler`, el 401 de `UnauthenticatedEntryPoint`, las
  `IllegalArgumentException` del dominio que llegan al cliente) pasan a ser claves de dos archivos
  de textos, `messages.properties` (español) y `messages_en.properties` (inglés). El español copia la
  redacción de hoy, palabra por palabra.
- El idioma de la respuesta de error se elige así: con Bearer válido, el `language` guardado del
  usuario; sin Bearer válido (rutas Basic, webhook de Telegram, cualquier 401), `Accept-Language`
  reducido a `es`/`en`, con `es` si falta, está mal formado o pide otro idioma.
- La consulta de sesión que el decoder ya hace en cada request Bearer devuelve también el idioma del
  usuario: no se agrega ninguna consulta.
- El `JSON_PARSING_ERROR` deja de copiar el motivo técnico de Spring y sale siempre con el texto fijo
  de hoy ("Cuerpo de la peticion invalido"); una `IllegalArgumentException` sin clave conocida sale
  con un texto genérico en vez de su mensaje crudo. Los dos casos dejan de exponer detalle interno.
- Un test falla si una clave usada en el código no existe en los dos idiomas, si los dos archivos no
  tienen las mismas claves o si una clave no lleva los mismos argumentos en ambos.
- `docs/api/generalidades.md` documenta cómo se elige el idioma de `description`.

`code`, `field` y la forma `{"errors":[...]}` no cambian. No es un cambio incompatible: un usuario en
`es` sin cabecera recibe exactamente lo de hoy.

Decisiones del epic que aplica:

- El idioma se guarda en el usuario (`es`/`en`). Sin sesión el API usa `Accept-Language`, con `es`
  por defecto. (26-10-2026)
- El back traduce la `description` de los errores; el front la sigue mostrando tal cual. (26-10-2026)

## Fuera de alcance

- El `message` de las respuestas 200 del asistente, sus aclaraciones y el prompt del modelo, y los
  textos del bot de Telegram siguen en español (Fuera de alcance del epic, 26-10-2026). Cuando el
  asistente explica en su 200 un rechazo del alta, esos textos salen en español.
- Los catálogos (FIN-191) y el front (FIN-190, FIN-192, FIN-193).
- Los logs siguen en español; el mensaje de una `DomainException` en el log pasa a ser su clave.

## Capabilities

### New Capabilities

- `errores`: el formato común de los errores del API y el idioma de su `description`.

### Modified Capabilities

Ninguna.

## Impact

- `compartido`: `DomainError`, `DomainException`, `WebExceptionHandler`, `UnauthenticatedEntryPoint`,
  `UsuarioDelToken`, `SesionDelTokenPort`, `JwtConfig`, `SecurityConfig`, y un puerto y un adapter
  nuevos para resolver textos y un `LocaleContextResolver` propio.
- `core`, `ia` y `telegram`: unos 90 archivos cambian sus literales de error por claves
  (casos de uso, controladores, DTOs y validadores, adapters de salida, modelos del dominio).
  `SesionDelTokenR2dbcAdapter` lee también `language`.
- `ia/AssistantUseCase` resuelve los textos de un rechazo en español con el puerto nuevo.
- `src/main/resources`: `messages.properties`, `messages_en.properties` y `spring.messages` en
  `application.yaml`; lo mismo en `src/test/resources/application.yaml`.
- Tests: los que comparan `description()` o mensajes de `Violaciones` los resuelven en español con
  un soporte nuevo, así que siguen comparando el texto de hoy.
- `bruno/`: una carpeta nueva `errors/` con los casos en inglés; `bruno-personal/` la replica.
- Contrato: `docs/api/generalidades.md`, sección Errores.
