package com.oscargabriel.financeapp.ia.infrastructure.adapter.out.assistant;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext;
import com.oscargabriel.financeapp.ia.domain.model.AssistantContext.PendienteDelGrupo;
import com.oscargabriel.financeapp.ia.domain.model.AssistantConversation;
import com.oscargabriel.financeapp.ia.domain.model.AssistantDecision;
import com.oscargabriel.financeapp.ia.domain.model.AssistantFile;
import com.oscargabriel.financeapp.ia.domain.model.AssistantMessage;
import com.oscargabriel.financeapp.ia.domain.port.out.AssistantModelPort;

import io.netty.channel.ChannelOption;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;
import reactor.util.retry.Retry;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * generateContent de Gemini con function calling, una llamada por mensaje (design.md de FA-77). La
 * clave va en el header, nunca en la URL. El log de una falla dice el status y el tipo, nunca la
 * clave, el prompt, el texto o el archivo del usuario ni el cuerpo que devolvio Google. Reintenta una vez un 5xx, un
 * fallo de conexion o un intento lento, dentro del tope total (design.md de FIN-164).
 *
 * WebClient.builder() y no el bean: en Boot 4 el builder autoconfigurado vive en
 * spring-boot-starter-webclient, y para mandar un Map y leer un String no hace falta.
 */
@Component
@ConditionalOnProperty(name = "asistente.proveedor", havingValue = "gemini")
@Slf4j
public class GeminiAssistantAdapter implements AssistantModelPort {

    private static final Duration ESPERA_REINTENTO = Duration.ofMillis(500);
    private static final int MAX_OUTPUT_TOKENS = 8192;
    private static final int MAX_IN_MEMORY_BYTES = 1024 * 1024;
    private static final Pattern MARCADORES = Pattern.compile("\\{([a-z]+)\\}");
    private static final String NO_DISPONIBLE = "error.asistente.no-disponible";
    private static final Set<String> FUNCIONES_DEL_GRUPO = Set.of("corregir_movimiento", "confirmar_movimientos",
            "descartar_movimientos");

    private final WebClient webClient;
    private final String model;
    private final Duration timeout;
    private final Duration intento;
    private final ObjectMapper json;
    private final String instrucciones;
    private final String aclaracionPendiente;
    private final String grupoRecordado;
    private final List<JsonNode> funciones;
    private final List<JsonNode> funcionesSinGrupo;

    public GeminiAssistantAdapter(
            @Value("${asistente.gemini.api-key}") String apiKey,
            @Value("${asistente.gemini.model}") String model,
            @Value("${asistente.gemini.base-url}") String baseUrl,
            @Value("${asistente.gemini.timeout}") Duration timeout,
            @Value("${asistente.gemini.timeout-intento}") Duration intento,
            ObjectMapper json) {
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(crearHttpClient(intento)))
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(MAX_IN_MEMORY_BYTES))
                .defaultHeader("x-goog-api-key", apiKey)
                .build();
        this.model = model;
        this.timeout = timeout;
        this.intento = intento;
        this.json = json;
        this.instrucciones = leer("asistente/instrucciones.txt");
        this.aclaracionPendiente = leer("asistente/aclaracion-pendiente.txt");
        this.grupoRecordado = leer("asistente/grupo-recordado.txt");
        this.funciones = json.readTree(leer("asistente/funciones.json")).valueStream().toList();
        this.funcionesSinGrupo = funciones.stream()
                .filter(f -> !FUNCIONES_DEL_GRUPO.contains(f.path("name").asString()))
                .toList();
    }

    static HttpClient crearHttpClient(Duration timeoutIntento) {
        int connectTimeoutMs = Math.max(1, (int) Math.min(5_000L, timeoutIntento.toMillis()));
        return HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMs);
    }

    /**
     * Un reintento si Gemini responde 5xx, la conexion falla o un intento pasa de su tope; el tope total cubre los dos
     * intentos (design.md de FIN-164). El cuerpo se arma una vez: la llamada no tiene efectos y es segura de repetir.
     */
    @Override
    public Mono<AssistantDecision> interpretar(AssistantMessage mensaje, AssistantContext contexto) {
        return Mono.defer(() -> {
            Map<String, Object> cuerpo = cuerpo(mensaje, contexto);
            return llamada(cuerpo)
                    .timeout(intento)
                    .retryWhen(Retry.fixedDelay(1, ESPERA_REINTENTO)
                            .filter(GeminiAssistantAdapter::reintentable)
                            .doBeforeRetry(senal -> log.warn("{}, se reintenta", motivo(senal.failure())))
                            .onRetryExhaustedThrow((spec, senal) -> senal.failure()))
                    .timeout(timeout)
                    .map(this::decision);
        }).onErrorMap(e -> !(e instanceof DomainException), GeminiAssistantAdapter::noDisponible);
    }

    private Mono<String> llamada(Map<String, Object> cuerpo) {
        return Mono.defer(() -> webClient.post()
                .uri("/v1beta/models/{model}:generateContent", model)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(cuerpo)
                .retrieve()
                .bodyToMono(String.class));
    }

    private static boolean reintentable(Throwable e) {
        return e instanceof TimeoutException
                || e instanceof WebClientRequestException
                || (e instanceof WebClientResponseException respuesta && respuesta.getStatusCode().is5xxServerError());
    }

    private static String motivo(Throwable e) {
        return e instanceof WebClientResponseException respuesta
                ? "Gemini respondio status=" + respuesta.getStatusCode().value()
                : "Gemini fallo: " + e.getClass().getSimpleName();
    }

    private Map<String, Object> cuerpo(AssistantMessage mensaje, AssistantContext contexto) {
        return Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", instruccion(contexto)))),
                "contents", List.of(Map.of("role", "user", "parts", partes(mensaje))),
                "generationConfig", Map.of("maxOutputTokens", MAX_OUTPUT_TOKENS),
                "tools", List.of(Map.of("functionDeclarations",
                        contexto.grupo().isEmpty() ? funcionesSinGrupo : funciones)),
                // Con AUTO Gemini no hace cumplir required y devuelve llamadas sin tipo (FIN-272, decisión 1).
                "toolConfig", Map.of("functionCallingConfig", Map.of("mode", "VALIDATED")));
    }

    /**
     * El texto, si lo hay, y despues cada archivo en base64 dentro del mismo turno, en el orden en que llegaron
     * (design.md de FIN-57, decision 5, y de FIN-113, decision 6). inlineData y no la Files API, que guardaria el
     * archivo en Google.
     */
    private static List<Map<String, Object>> partes(AssistantMessage mensaje) {
        List<Map<String, Object>> partes = new ArrayList<>(mensaje.archivos().size() + 1);
        if (mensaje.texto() != null) {
            partes.add(Map.of("text", mensaje.texto()));
        }
        for (AssistantFile archivo : mensaje.archivos()) {
            partes.add(Map.of("inlineData", Map.of(
                    "mimeType", archivo.tipo().mime(),
                    "data", Base64.getEncoder().encodeToString(archivo.contenido()))));
        }
        return partes;
    }

    private String instruccion(AssistantContext contexto) {
        String base = plantilla(instrucciones, Map.of(
                "hoy", contexto.hoy().toString(),
                "cuentas", lista(contexto.cuentas().stream()),
                "tarjetas", lista(contexto.tarjetas().stream()),
                "categorias", lista(contexto.categorias().stream()
                        .map(c -> c.nombre() + ": " + c.ambito().name()))));
        String conAclaracion = contexto.pendiente() == null ? base : base + aclaracion(contexto.pendiente());
        return contexto.grupo().isEmpty() ? conAclaracion : conAclaracion + grupo(contexto.grupo());
    }

    /**
     * El ultimo registro, al final de la instruccion como la aclaracion (design.md de FIN-269, decision 4): una
     * linea por pendiente con su numero y sin id.
     */
    private String grupo(List<PendienteDelGrupo> pendientes) {
        return plantilla(grupoRecordado, Map.of("movimientos", pendientes.stream()
                .map(GeminiAssistantAdapter::linea)
                .collect(Collectors.joining("\n"))));
    }

    private static String linea(PendienteDelGrupo p) {
        return p.numero() + ". " + p.tipo() + " de " + p.monto() + " " + p.moneda() + " en " + enUnaLinea(p.cuenta())
                + (p.cuentaDestino() == null ? "" : " → " + enUnaLinea(p.cuentaDestino()))
                + (p.categoria() == null ? "" : ", categoría " + enUnaLinea(p.categoria()))
                + (p.descripcion() == null ? "" : ", «" + enUnaLinea(p.descripcion()) + "»")
                + ", " + p.fecha()
                + (p.cuotas() == null || p.cuotas() < 2 ? "" : ", " + p.cuotas() + " cuotas");
    }

    /** Un texto del usuario no cruza lineas: una descripcion con «\n3. …» no fabrica otra fila de la lista numerada. */
    private static String enUnaLinea(String texto) {
        return texto.replaceAll("[\r\n]", " ");
    }

    /**
     * La aclaracion que espera respuesta, al final de la instruccion y no en el turno user (design.md de FIN-136,
     * decision 3): un movimiento por linea, como la llamada que el modelo tendria que repetir.
     */
    private String aclaracion(AssistantConversation pendiente) {
        return plantilla(aclaracionPendiente, Map.of(
                "movimientos", pendiente.movimientos().stream()
                        .map(m -> "crear_movimiento " + json.writeValueAsString(FuncionesDelAsistente.argumentos(m)))
                        .collect(Collectors.joining("\n")),
                "aclaracion", enUnaLinea(pendiente.aclaracion())));
    }

    private static String plantilla(String texto, Map<String, String> valores) {
        return MARCADORES.matcher(texto).replaceAll(match -> {
            String valor = valores.get(match.group(1));
            return valor == null ? Matcher.quoteReplacement(match.group()) : Matcher.quoteReplacement(valor);
        });
    }

    private static String lista(java.util.stream.Stream<String> nombres) {
        String texto = nombres.map(n -> "- " + enUnaLinea(n)).collect(Collectors.joining("\n"));
        return texto.isEmpty() ? "(ninguna)" : texto;
    }

    /**
     * Todas las partes con functionCall, en orden: un mensaje puede traer varios movimientos (FIN-58). Sin candidatos
     * (Gemini bloqueo el mensaje) o sin funcion, no se hace nada: el texto que haya escrito el modelo no se usa.
     */
    private AssistantDecision decision(String respuesta) {
        JsonNode partes = json.readTree(respuesta).path("candidates").path(0).path("content").path("parts");
        return FuncionesDelAsistente.decision(partes.valueStream()
                .map(parte -> parte.path("functionCall"))
                .filter(llamada -> !llamada.isMissingNode())
                .map(llamada -> new FuncionesDelAsistente.Llamada(llamada.path("name").asString(), llamada.path("args")))
                .peek(this::registrar)
                .toList());
    }

    /**
     * FIN-277: que llamo el modelo, sin ningun valor del usuario salvo el numero del movimiento, que lo escribe el modelo:
     * solo sale si son de 1 a 3 digitos.
     */
    private void registrar(FuncionesDelAsistente.Llamada llamada) {
        if (log.isDebugEnabled()) {
            JsonNode numero = llamada.args().path("numero");
            log.debug("Llamada del modelo: {}{} claves={}", llamada.nombre(),
                    numero.isMissingNode() ? "" : " numero=" + (numero.asString().matches("\\d{1,3}")
                            ? numero.asString() : "?"),
                    List.copyOf(llamada.args().propertyNames()));
        }
    }

    private static DomainException noDisponible(Throwable e) {
        log.warn("{}", motivo(e));
        return new DomainException(ErrorCategory.UPSTREAM_FAILURE, ErrorCodes.EXTERNAL_SERVICE_ERROR, NO_DISPONIBLE,
                "server", e);
    }

    private static String leer(String ruta) {
        try (InputStream entrada = new ClassPathResource(ruta).getInputStream()) {
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer " + ruta, e);
        }
    }
}
