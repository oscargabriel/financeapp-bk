# Tasks

## 1. Rate limit en memoria para chats no vinculados

Skills: `java-architect`, `bruno-cli`

- [x] 1.1 Crear `CupoDeChatsNoVinculados` en
  `src/main/java/com/oscargabriel/financeapp/telegram/application/usecase/CupoDeChatsNoVinculados.java`
  (`@Component`, `@RequiredArgsConstructor`, inyectando `Clock`) con los métodos
  `estaLimitado(long chatId)`, `admitir(long chatId)`, `limpiar(long chatId)` y `reiniciar()`,
  tope de 5 mensajes/minuto por `chatId` y mapa `ConcurrentHashMap<Long, List<Instant>>` acotado a
  1000 entradas (desalojando primero vencidas y luego la más antigua, con `ReentrantLock` solo en
  altas/desalojos). **Riesgo** (disponibilidad y seguridad del webhook): verificar con
  `CupoDeChatsNoVinculadosTest` en
  `src/test/java/com/oscargabriel/financeapp/telegram/application/usecase/CupoDeChatsNoVinculadosTest.java`
  (admite hasta 5 en 1 min, bloquea el 6.º, libera tras 1 min, `limpiar` resetea un chat, acota el
  mapa a 1000 entradas desalojando vencidas y más antiguas, y concurrencia básica).
- [x] 1.2 Integrar `CupoDeChatsNoVinculados` en
  `src/main/java/com/oscargabriel/financeapp/telegram/application/usecase/AtenderUpdateUseCase.java`:
  cortar en `atenderMensaje` y `atenderBoton` si `cupoNoVinculados.estaLimitado(chatId)` es `true`
  antes de llamar a `updates.primeraVez(updateId)`, `chats.*` o `bot.*`; registrar con
  `cupoNoVinculados.admitir(chatId)` solo en ramas no vinculadas (`!privado()`, `sinVincular()`,
  `abrirEnlace()` con enlace inválido o proceso de vinculación aún no vinculado, botón no privado o
  sin vincular) devolviendo `Mono.empty()` si se supera el cupo; y llamar a
  `cupoNoVinculados.limpiar(chatId)` en `vincular(...)`. **Riesgo** (disponibilidad y seguridad del
  webhook): verificar con `AtenderUpdateUseCaseTest` en
  `src/test/java/com/oscargabriel/financeapp/telegram/application/usecase/AtenderUpdateUseCaseTest.java`
  (el 6.º mensaje de un chat no vinculado no toca `updates`, `chats` ni `bot`; un chat vinculado no
  se limita tras más de 5 mensajes; tras vincularse se limpia su cupo; y se conservan todos los
  casos existentes).
- [x] 1.3 Inyectar `CupoDeChatsNoVinculados` en
  `src/test/java/com/oscargabriel/financeapp/telegram/infrastructure/adapter/in/web/TelegramWebhookIT.java`,
  llamar a `reiniciar()` en `@BeforeEach` y agregar un test que envíe 6 mensajes de un chat no
  vinculado y verifique que el 6.º responde 200 sin llamar a `UpdatesAtendidosPort`,
  `ChatsVinculadosPort` ni `BotDeTelegramPort`. Verificar ejecutando `TelegramWebhookIT`.
- [x] 1.4 Cambiar `from.id`, `chat.id` y `contact.user_id` de `777001` a `777002` en
  `bruno/telegram/webhook-start-token-inexistente.yml` y
  `bruno/telegram/webhook-contacto-sin-enlace.yml` (y actualizar su `docs`) para que los tests
  negativos previos a la vinculación de Ana no agoten el cupo de 5/min del chat `777001` durante
  `bru run` (no cambia el contrato ni la ruta del endpoint, por lo que no requiere cambios en
  `bruno-personal/`). Verificar en el paso 4 con `verificar-bruno.ps1`.

## 2. Validar `file_id` nulo o en blanco en `TelegramUpdateRequest`

- [x] 2.1 Filtrar `fileId != null && !fileId.isBlank()` (y elementos nulos en `photo`) en el método
  privado `archivo(Message m)` de
  `src/main/java/com/oscargabriel/financeapp/telegram/infrastructure/adapter/in/web/dto/TelegramUpdateRequest.java`,
  eligiendo la última `PhotoSize` válida en `photo` o cayendo a `voice`/`audio`/`null` sin lanzar
  `NullPointerException`. **Riesgo** (disponibilidad del webhook): verificar con
  `TelegramUpdateRequestTest` en
  `src/test/java/com/oscargabriel/financeapp/telegram/infrastructure/adapter/in/web/dto/TelegramUpdateRequestTest.java`
  (foto con `file_id` nulo/en blanco, foto con elemento nulo, foto cuyo último tamaño tiene `file_id`
  nulo y el anterior válido, `voice` y `audio` con `file_id` nulo o en blanco, y casos existentes de
  foto/voz/audio válidos).

## 3. Desacoplar purga en `TelegramUpdateR2dbcAdapter`

Skills: `java-architect`

- [x] 3.1 Inyectar `Clock` en
  `src/main/java/com/oscargabriel/financeapp/telegram/infrastructure/adapter/out/persistence/TelegramUpdateR2dbcAdapter.java`
  y reemplazar el `DELETE` en cada llamada de `primeraVez(long updateId)` por una purga muestreada
  por ventana de tiempo (1 hora, `AtomicReference<Instant>` con `compareAndSet`) ejecutada tras el
  `INSERT` dentro del pipeline reactivo con `onErrorResume` para que un fallo en la purga no
  impida devolver el resultado del `INSERT`. **Riesgo** (disponibilidad del webhook): verificar con
  `TelegramUpdateR2dbcAdapterTest` en
  `src/test/java/com/oscargabriel/financeapp/telegram/infrastructure/adapter/out/persistence/TelegramUpdateR2dbcAdapterTest.java`
  (dos llamadas dentro de la misma hora ejecutan solo un `DELETE` y dos `INSERT`; tras avanzar 1
  hora vuelve a purgar; un error en `DELETE` no falla `primeraVez`; y un `update_id` duplicado
  devuelve `false`).

## 4. Verificación

- [x] 4.1 Correr `.\gradlew.bat build` y `pwsh -NoProfile -File .claude/scripts/verificar-bruno.ps1 -RecargarDatos`
  (a través de `verificar`) y reportar los conteos reales en verde (suite JUnit, cobertura JaCoCo y
  colección Bruno).
