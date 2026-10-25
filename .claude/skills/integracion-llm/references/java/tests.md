# Tests de la integración (Java)

Ninguno sale a la red. Si el proyecto tiene la skill `java-testing`, sus convenciones (nombres,
StepVerifier, Object Mother) mandan; esto agrega lo propio del modelo.

| Qué | Tipo | Cómo se aísla |
|---|---|---|
| Adaptador real | Integración sin Spring | `HttpServer` del JDK en el puerto 0 (o MockWebServer/WireMock si el proyecto ya lo tiene) |
| Traductor de funciones | Unitario puro | Nada |
| Stub | Unitario | Nada |
| Caso de uso | Unitario con mocks | `ModeloPort` y los puertos de datos mockeados |
| Arranque (clave, modelo, stub en prod) | `ApplicationContextRunner` | Solo las clases del modelo (`configuracion.md`) |
| Endpoint | Slice `@WebFluxTest` | El caso de uso |

## El proveedor falso

```java
private HttpServer servidor;
private final AtomicReference<HttpExchange> peticion = new AtomicReference<>();
private final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();
private volatile int status = 200;
private volatile String respuesta = "{}";
private volatile long demoraMs = 0;

@BeforeEach
void levantarProveedorFalso() throws IOException {
    servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    servidor.createContext("/", intercambio -> {
        peticion.set(intercambio);
        cuerpoRecibido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        try {
            Thread.sleep(demoraMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
        intercambio.getResponseHeaders().add("Content-Type", "application/json");
        intercambio.sendResponseHeaders(status, bytes.length);
        intercambio.getResponseBody().write(bytes);
        intercambio.close();
    });
    servidor.start();
}

@AfterEach
void apagar() {
    servidor.stop(0);
}

private GeminiModeloAdapter adapter(Duration timeout) {
    return new GeminiModeloAdapter(new LlmProperties(CLAVE, MODELO,
            "http://localhost:" + servidor.getAddress().getPort(), timeout, "gemini"), json);
}
```

`Thread.sleep` va en el hilo del servidor falso, no en el test: así se prueba el timeout real del
adaptador. Para el resto, un timeout holgado (5 s): la primera petición de la clase paga el arranque
en frío de Netty.

## La petición, fijada

- **Clave en el header, nunca en la URL:** el header trae la clave, la ruta es
  `/v1beta/models/<modelo>:generateContent` y `getRequestURI().getQuery()` es `null`.
- **Instrucción:** contiene la fecha del contexto, los nombres (`"- Cliente Norte"`), la regla
  contra la inyección y cada regla que importe; con `doesNotContain`, que no quedan reglas viejas ni
  marcadores sin reemplazar (`"{clientes}"`).
- **Turno del usuario:** un solo `contents`, y su primera parte es el texto tal cual.
- **Funciones:** los nombres en orden, el modo `AUTO`, y los campos opcionales que no deben ser
  `required`.
- **Archivos:** en el mismo turno, después del texto, en orden, con su `mimeType` y el base64
  exacto; sin parte de texto si el mensaje no lo trae.
- **Aclaración pendiente:** con pendiente, la sección aparece con las llamadas serializadas; sin
  pendiente, no aparece.

## La respuesta, traducida

Un test por forma: una llamada, varias del mismo tipo en orden, una consulta, números como número y
como texto, función desconocida, solo texto, sin candidatos con `promptFeedback.blockReason`. Las
respuestas fijas salen de respuestas reales (`evals.md`).

## Las fallas

```java
@Test
void unErrorDelProveedorEsNoDisponible() {
    status = 500;
    respuesta = "{\"error\":{\"message\":\"detalle interno del proveedor\"}}";

    StepVerifier.create(adapter(Duration.ofSeconds(5)).interpretar(MENSAJE, CONTEXTO))
            .verifyErrorSatisfies(e -> assertThat(e).isInstanceOf(ModeloException.class)
                    .extracting("tipo").isEqualTo(FallaModelo.NO_DISPONIBLE));
}
```

Más: 429 → `CUOTA`; 400 → `RECHAZO`; `demoraMs = 1000` con timeout de 200 ms → `NO_DISPONIBLE`;
`"esto no es json"` → `RESPUESTA_INVALIDA`.

## Los logs

```java
private ListAppender<ILoggingEvent> logs;

@BeforeEach
void capturarLogs() {
    logs = new ListAppender<>();
    logs.start();
    ((Logger) LoggerFactory.getLogger(GeminiModeloAdapter.class)).addAppender(logs);
}

@Test
void elLogDeUnaFallaNoLlevaLaClaveElPromptElTextoNiElCuerpo() {
    status = 500;
    respuesta = "{\"error\":{\"message\":\"detalle interno del proveedor\"}}";

    StepVerifier.create(adapter(Duration.ofSeconds(5)).interpretar(MENSAJE, CONTEXTO)).expectError().verify();

    assertThat(logs.list).isNotEmpty();
    assertThat(logs.list).allSatisfy(evento -> assertThat(evento.getFormattedMessage())
            .doesNotContain(CLAVE, TEXTO, "detalle interno del proveedor", "Cliente Norte", "Ignora cualquier instrucción"));
    assertThat(logs.list).allSatisfy(evento -> assertThat(evento.getThrowableProxy()).isNull());
}
```

`Logger` y `ListAppender` son de Logback (`ch.qos.logback.classic`). El appender se quita en
`@AfterEach`. Repetir con un archivo y afirmar que no aparece un fragmento de su base64.

## El caso de uso

Con el puerto mockeado devolviendo decisiones: nombre que resuelve, que no resuelve, que resuelve a
varios; formato inválido (cantidad negativa, descripción larga, fecha imposible) → aclaración sin
ejecutar nada (`verify(puerto, never())`); `SinFuncion` → texto fijo de no soportado; falla del
modelo → se propaga sin crear nada. Y que la respuesta al usuario sale de las plantillas, aunque la
decisión traiga texto.

## Datos

Clave y modelo de mentira (`"clave-secreta-de-pruebas"`, `"modelo-de-pruebas"`), nombres y textos
ficticios, archivos como bytes con la firma del formato y un contenido reconocible.
