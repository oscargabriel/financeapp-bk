# Tasks

## 1. `GET /api/assistant/limits`

Skills: `java-architect` (DTO nuevo y endpoint sin puerto), `bruno-cli`.

- [x] 1.1 Requests de Bruno en `bruno/assistant/`, escritos antes del endpoint y fallando con 404:
  `limites.yml` (seq 103: 200 con `maxImages` 3, `maxAudios` 1, `maxFileBytes` 5242880,
  `maxTotalBytes` 10485760, `maxTextLength` 1000 y las dos listas de tipos exactas, en el orden de la
  spec), `limites-sin-credenciales.yml` (seq 104: sin `http.auth`, 401 `UNAUTHENTICATED` en
  `authorization` y `WWW-Authenticate: Bearer`, como `sin-credenciales.yml`) y
  `limites-con-basic.yml` (seq 105: 401, como `con-basic.yml`). Se verifica con
  `bru run assistant/limites.yml -r --env local` contra la app levantada: falla antes de 1.4 y pasa
  después.
- [x] 1.2 `AssistantMessage.MAX_AUDIOS = 1` en `ia/domain/model/AssistantMessage.java`, con un
  javadoc que diga que `AUDIO_REPETIDO` no la cita. `LectorDeMensajeMultipart` la usa en `parte`
  (`lectura.maxImagenes + AssistantMessage.MAX_AUDIOS`) y en `mensaje`
  (`audios > AssistantMessage.MAX_AUDIOS`). Refactor sin cambio de comportamiento: se verifica con
  `LectorDeMensajeMultipartTest` y `AssistantControllerTest.ConArchivo` en verde sin tocarlos.
- [x] 1.3 Tests primero, en `AssistantControllerTest` (`ia/infrastructure/adapter/in/web/`), una
  `@Nested class Limites` con `GET /assistant/limits`:
  `conElTokenPublicaLosLimitesPorDefecto` (los cinco números y las dos listas exactas, y
  `verifyNoInteractions(assistant)`), `sinTokenEsUn401` (código, campo y `WWW-Authenticate: Bearer`)
  y `conLaCredencialBasicEsUn401`. Y una clase nueva
  `AssistantControllerConCincoImagenesTest`, con el mismo `@WebFluxTest`/`@Import` y
  `@TestPropertySource(properties = "asistente.max-imagenes=5")`:
  `publicaCincoYRechazaSeis` (`maxImages` 5, y un multipart con seis imágenes da 400
  `VALIDATION_ERROR` en `file`) y `cincoImagenesPasan`. Fallan con 404 antes de 1.4.
- [x] 1.4 DTO `AssistantLimitsResponse` en `ia/infrastructure/adapter/in/web/dto/`: record con
  `maxImages`, `maxAudios`, `maxFileBytes`, `maxTotalBytes`, `maxTextLength`, `imageTypes`,
  `audioTypes`, y una fábrica `con(int maxImagenes)` que toma `AssistantMessage.MAX_AUDIOS`,
  `AssistantFile.TOPE_BYTES`, `AssistantMessage.TOPE_TOTAL_BYTES`, `AssistantMessageRequest.TOPE` y
  `AssistantFileType.values()` separados con `esAudio()`. Método `limits()` con
  `@GetMapping("/limits")` en `AssistantController` que devuelve
  `Mono.just(AssistantLimitsResponse.con(maxImagenes))`, y una línea en el javadoc de la clase.
  Se verifica con los tests de 1.3 y los requests de 1.1 en verde.
- [x] 1.5 Contrato: sección `### GET /api/assistant/limits` en `docs/api/asistente.md` (Bearer, la
  respuesta de ejemplo de design.md, qué significa cada campo, que N lo fija el servicio con
  `ASISTENTE_MAX_IMAGENES`), una frase en la tabla del multipart que remita a ella, y la fila del
  endpoint en `docs/api/contrato-api.md` junto a la de `POST /api/assistant/messages`. Se verifica
  leyendo que los valores del ejemplo coincidan con los asserts de `limites.yml`.
- [x] 1.6 Replicar en `bruno-personal/asistente/` un `limites.yml` con el `GET`, la autenticación
  heredada de la colección y sin asserts. Sin ejecutarlo: apunta a Neon.

## 2. Verificación

- [x] 2.1 `.\gradlew.bat build` en verde con los conteos de tests y la cobertura de línea y de rama.
- [x] 2.2 `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos` en verde, con los
  conteos de requests y asserts y sin requests omitidos.
