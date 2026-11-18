# Puerto y adaptador del modelo (Java 25 + Spring Boot 4 WebFlux)

## Dónde vive cada cosa

| Pieza | Capa | Conoce al proveedor |
|---|---|---|
| `ModeloPort` (`Mono<Decision> interpretar(Mensaje, Contexto)`) | `domain/port/out` | No |
| `Decision` (sealed: `CrearPedidos`, `ConsultarPedidos`, `SinFuncion`) | `domain/model` | No |
| `Contexto` (hoy, nombres del usuario, pendiente) | `domain/model` | No |
| Caso de uso: arma el contexto, valida, resuelve, ejecuta y redacta | `application/usecase` | No |
| `GeminiModeloAdapter`, `StubModeloAdapter`, traductor de funciones | `infrastructure/adapter/out/modelo` | Sí, solo aquí |

El contrato del puerto se escribe en su Javadoc: **nunca completa vacío**; si el modelo no responde,
responde un error o algo que no se entiende, emite la excepción propia con el tipo de falla
(`errores.md`). El caso de uso no ve `WebClientResponseException` ni JSON del proveedor.

## El adaptador

```java
@Component
@ConditionalOnProperty(name = "llm.proveedor", havingValue = "gemini")
@Slf4j
public class GeminiModeloAdapter implements ModeloPort {

    private final WebClient web;
    private final LlmProperties props;
    private final ObjectMapper json;
    private final String instrucciones;
    private final JsonNode funciones;

    public GeminiModeloAdapter(LlmProperties props, ObjectMapper json) {
        this.web = WebClient.builder()
                .baseUrl(props.baseUrl())
                .defaultHeader("x-goog-api-key", props.apiKey())
                .build();
        this.props = props;
        this.json = json;
        this.instrucciones = Recursos.leer("modelo/instrucciones.txt");
        this.funciones = json.readTree(Recursos.leer("modelo/funciones.json"));
    }

    @Override
    public Mono<Decision> interpretar(Mensaje mensaje, Contexto contexto) {
        return Mono.defer(() -> web.post()
                        .uri("/v1beta/models/{modelo}:generateContent", props.modelo())
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(cuerpo(mensaje, contexto))
                        .retrieve()
                        .bodyToMono(String.class)
                        .timeout(props.timeout())
                        .map(this::decision))
                .onErrorMap(e -> !(e instanceof ModeloException), GeminiModeloAdapter::traducir);
    }
}
```

Decisiones y su porqué:

- **REST con `WebClient`, sin SDK.** El SDK del proveedor suele ser bloqueante y su versión no la
  gestiona el BOM de Spring (`modelo-y-costos.md`). Cambiar de API del proveedor queda aquí.
- **`WebClient.builder()` propio.** En Boot 4 el builder autoconfigurado vive en
  `spring-boot-starter-webclient`; si el proyecto ya lo tiene, inyectar `WebClient.Builder` suma la
  observabilidad configurada. Cualquiera de los dos, pero con `baseUrl` y header fijados aquí.
- **La clave en `defaultHeader`**, nunca en `.uri(...)`. El modelo entra como variable de plantilla
  (se codifica) y además se valida al arrancar (`configuracion.md`).
- **`Mono.defer`**: el cuerpo se arma en la suscripción, no al llamar `interpretar`.
- **`bodyToMono(String.class)` y `readTree`**: se lee solo lo que hace falta con `path(...)`, que
  no lanza si falta un nodo. Jackson 3 (`tools.jackson.databind`) en Boot 4: `readTree` lanza
  `JacksonException` sin checked exceptions.
- **`timeout` siempre**, y `onErrorMap` al final para que cubra también el timeout y el parseo.
- **Las instrucciones y las funciones se leen al construir**: si falta el recurso, la app no
  arranca.

## El cuerpo

```java
private Map<String, Object> cuerpo(Mensaje mensaje, Contexto contexto) {
    return Map.of(
            "systemInstruction", Map.of("parts", List.of(Map.of("text", instruccion(contexto)))),
            "contents", List.of(Map.of("role", "user", "parts", partes(mensaje))),
            "tools", List.of(Map.of("functionDeclarations", funciones)),
            "toolConfig", Map.of("functionCallingConfig", Map.of("mode", "AUTO")));
}

/** El texto, si lo hay, y después cada archivo en base64 en el mismo turno, en el orden de llegada. */
private static List<Map<String, Object>> partes(Mensaje mensaje) {
    List<Map<String, Object>> partes = new ArrayList<>();
    if (mensaje.texto() != null) {
        partes.add(Map.of("text", mensaje.texto()));
    }
    for (Archivo archivo : mensaje.archivos()) {
        partes.add(Map.of("inlineData", Map.of(
                "mimeType", archivo.tipo().mime(),
                "data", Base64.getEncoder().encodeToString(archivo.contenido()))));
    }
    return partes;
}

private String instruccion(Contexto contexto) {
    return instrucciones
            .replace("{hoy}", contexto.hoy().toString())
            .replace("{clientes}", lista(contexto.clientes()));
}

private static String lista(List<String> nombres) {
    String texto = nombres.stream().map(n -> "- " + n).collect(Collectors.joining("\n"));
    return texto.isEmpty() ? "(ninguna)" : texto;
}
```

- Archivos **inline**, no por la API de archivos del proveedor, que los guardaría del otro lado.
- El tipo del archivo sale de un enum propio con su MIME, validado por firma (bytes iniciales) en el
  adaptador de entrada, no del `Content-Type` que mandó el cliente.
- El texto del usuario va solo en el turno `user`; el contexto, solo en la instrucción.

## La respuesta

```java
/** Todas las partes con functionCall, en orden. Sin candidatos (bloqueado) o sin función: SinFuncion. */
private Decision decision(String respuesta) {
    JsonNode partes = json.readTree(respuesta).path("candidates").path(0).path("content").path("parts");
    return Funciones.decision(partes.valueStream()
            .map(parte -> parte.path("functionCall"))
            .filter(llamada -> !llamada.isMissingNode())
            .map(llamada -> new Funciones.Llamada(llamada.path("name").asString(), llamada.path("args")))
            .toList());
}
```

El texto que el modelo haya escrito junto a las llamadas no se usa. La traducción de llamadas a
decisiones está en `function-calling.md` y la comparte el stub.

## La falla

```java
private static ModeloException traducir(Throwable e) {
    FallaModelo tipo = switch (e) {
        case WebClientResponseException r when r.getStatusCode().value() == 429 -> FallaModelo.CUOTA;
        case WebClientResponseException r when r.getStatusCode().value() == 400
                || r.getStatusCode().value() == 403 -> FallaModelo.RECHAZO;
        case JacksonException _ -> FallaModelo.RESPUESTA_INVALIDA;
        default -> FallaModelo.NO_DISPONIBLE;
    };
    if (e instanceof WebClientResponseException r) {
        log.warn("Modelo respondio status={} -> {}", r.getStatusCode().value(), tipo);
    } else {
        log.warn("Modelo fallo: {} -> {}", e.getClass().getSimpleName(), tipo);
    }
    return new ModeloException(tipo);
}
```

- **Sin causa** en la excepción propia: `WebClientResponseException` guarda la URL y el cuerpo, y un
  manejador global que loguee la traza los imprimiría. Si el proyecto necesita la causa para
  depurar, el manejador global no loguea la de este tipo.
- `ModeloException` lleva el tipo; el `WebExceptionHandler` del proyecto lo traduce a su formato de
  error común con el status y el código propio (`errores.md`). Si el proyecto usa una excepción de
  dominio genérica con categoría y código (como un
  `DomainException(ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR, ...)`), se
  usa esa en vez de crear otra.
- Sin `retry`: la política por defecto es ninguno.
