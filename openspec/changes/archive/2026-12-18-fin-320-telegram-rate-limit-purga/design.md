# Design

## Context

Ver `proposal.md` para el origen (FIN-320, epic FIN-11) y la motivación. El módulo `telegram`
procesa updates en `AtenderUpdateUseCase`, deserializa en `TelegramUpdateRequest` y deduplica
`update_id` en `TelegramUpdateR2dbcAdapter`. El proyecto corre en Cloud Run con CPU throttled fuera
de requests y en una sola instancia (decisión de FIN-11 del 15-12-2026 y FIN-13), y ya tiene el
patrón de mapa en memoria acotado en `ia/application/usecase/CupoDeMensajes.java`.

## Goals / Non-Goals

**Goals:**
- Cortar el tráfico repetido de chats no vinculados antes de tocar `UpdatesAtendidosPort`,
  `ChatsVinculadosPort` o `BotDeTelegramPort`, sin afectar a chats vinculados.
- Evitar `NullPointerException` al recibir `file_id` nulo/en blanco o elementos nulos en `photo`.
- Eliminar el `DELETE` en cada update de `TelegramUpdateR2dbcAdapter.primeraVez()` manteniendo la
  limpieza de filas de más de 2 días.

**Non-Goals:**
- Límite distribuido entre instancias.
- Cambiar el esquema SQL o el contrato HTTP de `POST /api/telegram/webhook`.

## Decisions

### 1. Rate limit en memoria para chats no vinculados (`CupoDeChatsNoVinculados`)

Se crea el componente `@Component CupoDeChatsNoVinculados` en `telegram/application/usecase/`, con
constantes `MAX_MENSAJES_POR_MINUTO = 5`, `VENTANA = Duration.ofMinutes(1)` y `MAX_ENTRADAS = 1000`,
inyectando `Clock` (sin propiedades nuevas en `application.yaml`, ya que los límites son fijos según
la decisión del epic). Usa `ConcurrentHashMap<Long, List<Instant>>`, `AtomicReference<Instant>` para
monotonía del reloj y un `ReentrantLock` solo para altas/desalojos (el mismo patrón concurrente y
acotado de `CupoDeMensajes` en `ia/`): primero desaloja entradas cuya última marca venció la ventana
de 1 minuto y, si sigue lleno, la entrada con la marca más antigua.

Para cumplir a la vez «solo para chats no vinculados» y «antes de consultar BD o responder»:
- Al inicio de `atenderMensaje` y `atenderBoton` (cuando `chatId != null`), **antes** de llamar a
  `updates.primeraVez(updateId)` o a `chats.*`, se comprueba `cupoNoVinculados.estaLimitado(chatId)`.
  Si devuelve `true`, se retorna `Mono.empty()` de inmediato (HTTP 200 sin tocar BD ni Bot API).
- Si no está limitado aún, el flujo continúa y solo las ramas que no pertenecen a un chat vinculado
  (`!privado()`, `sinVincular()`, `abrirEnlace()` cuando el token es inválido, o botón de chat no
  vinculado/no privado, así como el flujo de vinculación mientras el chat sigue sin vincular)
  registran el intento con `cupoNoVinculados.admitir(chatId)`:
  - Si `admitir(chatId)` devuelve `false` (por ejemplo, en ráfagas concurrentes que cruzaron el
    chequeo inicial), devuelve `Mono.empty()` sin consultar `pedidoAbierto` ni contestar.
- Cuando `vincular(...)` completa con éxito, se llama a `cupoNoVinculados.limpiar(chatId)` para
  liberar la entrada del chat recién vinculado.
- Un chat ya vinculado nunca llama a `admitir(chatId)`, por lo que nunca entra al mapa ni es
  limitado.

**Alternativas descartadas:**
- *Aplicar el rate limit después de `chats.usuarioDelChat(chatId)`*: no cumpliría «antes de consultar
  BD» y permitiría inundar PostgreSQL con `INSERT` en `telegram_updates` y `SELECT` en
  `telegram_chats`.
- *Limitar todos los chats (vinculados y no vinculados) por igual antes de BD*: bloquearía a usuarios
  vinculados que manden más de 5 mensajes por minuto (su cupo es 10/min en `CupoDeMensajes`).

### 2. Filtrado de `file_id` en `TelegramUpdateRequest.archivo()`

Se introduce el helper privado `tieneFileId(String fileId)` (`fileId != null && !fileId.isBlank()`).
En `archivo(Message m)`:
- En `m.photo()`: recorre la lista desde el final y devuelve el primer `PhotoSize` no nulo con
  `tieneFileId(foto.fileId())`. Si ninguno es válido, cae a `voice`/`audio`/`null`.
- En `m.voice()` y `m.audio()`: solo construye `ArchivoDeTelegram` si `tieneFileId(...)` es `true`.

**Alternativas descartadas:**
- *Validar `@NotBlank` con Bean Validation en `PhotoSize`/`Media`*: rechazaría con 400 updates
  malformados de Telegram, haciendo que Telegram los reintente indefinidamente (va contra el
  principio de `TelegramUpdateRequest`: solo `update_id`, `chat.id` y `callback_query.id` dan 400).

### 3. Purga muestreada por tiempo en `TelegramUpdateR2dbcAdapter.primeraVez()`

`TelegramUpdateR2dbcAdapter` inyecta `Clock` junto a `DatabaseClient` y mantiene un
`AtomicReference<Instant> ultimaPurga` inicializado en `Instant.MIN` y una ventana de purga de 1 hora
(`INTERVALO_PURGA = Duration.ofHours(1)`).

En `primeraVez(long updateId)`:
1. Ejecuta directamente `ANOTAR` (`INSERT ... ON CONFLICT (update_id) DO NOTHING`).
2. Comprueba si pasó al menos `INTERVALO_PURGA` desde `ultimaPurga` mediante un `compareAndSet`
   atómico (para que en una ráfaga concurrente solo un hilo dispare el `DELETE`).
3. Solo cuando gana el `compareAndSet`, encadena `OLVIDAR_VIEJOS` tras el `INSERT` dentro del mismo
   pipeline reactivo, con `.onErrorResume(...)` logueando solo el tipo de excepción para que un fallo
   en la purga nunca impida devolver el resultado del `INSERT`.

**Alternativas descartadas:**
- *`@Scheduled` con `@EnableScheduling`*: el proyecto no usa scheduling; en Cloud Run la CPU queda
  throttled entre requests y un job en segundo plano fallaría periódicamente contra `localhost:65535`
  en los `@SpringBootTest`.
- *Fire-and-forget con `.subscribe()`*: antipatrón en WebFlux y riesgoso en Cloud Run porque la
  instancia congela la CPU al devolver el 200 HTTP, dejando la consulta R2DBC a medias.
- *Muestreo cada N updates sin ventana de tiempo*: bajo baja carga tardaría demasiado y bajo ráfagas
  ejecutaría muchos `DELETE` seguidos; la ventana de tiempo garantiza como mucho 1 `DELETE` por hora.

### 4. Ajuste de `chat.id` en `bruno/telegram/`

En `bruno/telegram/`, `seq` 16 (`webhook-start-token-inexistente.yml`) y `seq` 17
(`webhook-contacto-sin-enlace.yml`) usan `chat.id: 777001` antes de `seq` 20–25 (que usan `777001`
para probar contacto ajeno y luego vincular a Ana), sumando 6 mensajes sin vincular en < 2 segundos
sobre `777001`. Se cambia el chat de esos dos requests de prueba negativa a `777002` (libre en
`bruno/` y `test-data.sql`), conservando intacta la aserción de que Ana sigue sin vincular.

## Risks / Trade-offs

- [Un chat sin vincular que falla 5 intentos seguidos de vinculación debe esperar 1 minuto] →
  Alineado con la decisión de FIN-11 (15-12-2026); el flujo normal de vinculación usa 2 mensajes
  (`/start <token>` y contacto propio).
- [En `TelegramWebhookIT` los tests comparten el contexto Spring y el bean `CupoDeChatsNoVinculados`]
  → Inyectar `CupoDeChatsNoVinculados` en `TelegramWebhookIT` y reiniciar su estado en `@BeforeEach`
  para mantener aislamiento entre tests.
- [El primer update tras arrancar la instancia ejecuta `OLVIDAR_VIEJOS` una vez] → Costo amortizado
  (a lo sumo 1 `DELETE` por hora); los fallos en la purga se registran y no rompen `primeraVez`.
