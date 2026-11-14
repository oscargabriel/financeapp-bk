// Depende de tipos de WebFlux (RouterFunction, ServerResponse): vive en infrastructure, no en domain.
package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.webflux.autoconfigure.error.AbstractErrorWebExceptionHandler;
import org.springframework.boot.webflux.error.ErrorAttributes;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.stereotype.Component;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.RequestPredicates;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;

import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DemasiadasPeticionesException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.domain.port.out.TextoTraducidoPort;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.dto.ErrorDetail;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.dto.ErrorResponse;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.out.TextoTraducidoMessageSourceAdapter;
import com.oscargabriel.financeapp.compartido.infrastructure.config.IdiomaConfig;
import com.oscargabriel.financeapp.compartido.infrastructure.config.ResourcesWebPropertiesConfig;

import io.r2dbc.spi.R2dbcException;
import io.r2dbc.spi.R2dbcTimeoutException;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.ObjectMapper;

/**
 * Handler global de errores para WebFlux — la alternativa reactiva a @ControllerAdvice, que es
 * servlet-only. Todos los errores salen con el mismo JSON: {"errors":[{code, description, field}]}.
 * El dominio y las constraints traen la clave de cada texto; aqui se resuelven en el idioma de la
 * peticion (exchange.getLocaleContext(), ver IdiomaDeLaPeticion).
 *
 * Para agregar un tipo de excepcion: un case nuevo en el switch, SIEMPRE antes del default y
 * antes de su supertipo (el switch de patrones no admite un subtipo dominado).
 *
 * El @Import trae lo que exige el constructor: el bean WebProperties.Resources, los textos por
 * idioma y el resolver de idioma. @WebFluxTest registra este handler pero no las @Configuration
 * del proyecto, y sin el import cada slice web tendria que acordarse de importarlos.
 */
@Component
@Import({ResourcesWebPropertiesConfig.class, MessageSourceAutoConfiguration.class, IdiomaConfig.class,
        TextoTraducidoMessageSourceAdapter.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class WebExceptionHandler extends AbstractErrorWebExceptionHandler {

    private final ObjectMapper objectMapper;

    private final TextoTraducidoPort textos;

    public WebExceptionHandler(ErrorAttributes errorAttributes,
            WebProperties.Resources resources,
            ApplicationContext applicationContext,
            ServerCodecConfigurer configurer,
            ObjectMapper objectMapper,
            TextoTraducidoPort textos) {
        super(errorAttributes, resources, applicationContext);
        setMessageWriters(configurer.getWriters());
        this.objectMapper = objectMapper;
        this.textos = textos;
    }

    @Override
    protected RouterFunction<ServerResponse> getRoutingFunction(ErrorAttributes errorAttributes) {
        return RouterFunctions.route(RequestPredicates.all(), this::renderErrorResponse);
    }

    private Mono<ServerResponse> renderErrorResponse(ServerRequest request) {
        Throwable ex = getError(request);
        Locale idioma = request.exchange().getLocaleContext().getLocale();

        return switch (ex) {
            // Debe ir antes de DomainException, que es su supertipo.
            case DemasiadasPeticionesException dpe -> respond(cuerpoDe(dpe, idioma),
                    statusDe(dpe.getCategory()), idioma, segundosDe(dpe.getEspera()));

            case DomainException de -> respond(cuerpoDe(de, idioma), statusDe(de.getCategory()), idioma);

            case WebExchangeBindException bindEx -> {
                List<ErrorDetail> errors = bindEx.getBindingResult().getAllErrors().stream()
                        .map(err -> err instanceof FieldError fe
                                ? validacion(fe.getDefaultMessage(), fe.getField(), idioma)
                                : validacion(err.getDefaultMessage(), "unknown", idioma))
                        .toList();
                yield respond(new ErrorResponse(errors), HttpStatus.BAD_REQUEST, idioma);
            }

            // Validacion de metodo: constraints sobre el parametro, como el lote de movimientos.
            // Debe ir antes de ResponseStatusException, que es su supertipo.
            case HandlerMethodValidationException hmve ->
                    respond(new ErrorResponse(detallesDe(hmve, idioma)), HttpStatus.BAD_REQUEST, idioma);

            // El reason de Spring es texto tecnico en ingles y filtra detalle del parser: solo va al log.
            case ServerWebInputException swie -> {
                log.warn("Cuerpo o parametro ilegible: {}", swie.getReason());
                yield respond(single(ErrorCodes.JSON_PARSING_ERROR, "error.peticion.cuerpo-invalido", "body", idioma),
                        HttpStatus.BAD_REQUEST, idioma);
            }

            case NumberFormatException nfe -> {
                log.warn("Formato numerico invalido: {}", nfe.getMessage());
                yield respond(single(ErrorCodes.INVALID_NUMBER_FORMAT,
                        "error.peticion.numero-invalido", "parameter", idioma), HttpStatus.BAD_REQUEST, idioma);
            }

            case IllegalArgumentException iae ->
                    respond(argumentoInvalido(iae, idioma), HttpStatus.BAD_REQUEST, idioma);

            // Debe ir despues de ServerWebInputException, que es su subtipo.
            case ResponseStatusException rse -> {
                HttpStatusCode status = rse.getStatusCode();
                if (status.value() == HttpStatus.NOT_FOUND.value()) {
                    yield respond(single(ErrorCodes.NOT_FOUND, "error.peticion.recurso-no-encontrado", "request", idioma),
                            HttpStatus.NOT_FOUND, idioma);
                }
                // El codec corta el cuerpo al pasar spring.codec.max-in-memory-size, antes de que
                // exista un DTO que validar: el cliente tiene que saber que es el tamano y no el contenido.
                if (status.value() == HttpStatus.CONTENT_TOO_LARGE.value()) {
                    yield respond(single(ErrorCodes.PAYLOAD_TOO_LARGE,
                            "error.peticion.cuerpo-grande", "body", idioma), HttpStatus.CONTENT_TOO_LARGE, idioma);
                }
                log.warn("Peticion rechazada con status={}: {}", status.value(), rse.getReason());
                yield respond(single(ErrorCodes.VALIDATION_ERROR,
                        "error.peticion.no-procesada", "request", idioma), HttpStatus.valueOf(status.value()), idioma);
            }

            // Agregar casos nuevos arriba de este default.
            default -> {
                String motivo = motivoDeLaBase(ex);
                if (motivo != null) {
                    log.error("La base no respondio a tiempo ({}): {}", motivo, ex.getMessage(), ex);
                } else {
                    log.error("Excepcion no manejada: {}", ex.getMessage(), ex);
                }
                yield respond(single(ErrorCodes.INTERNAL_SERVER_ERROR,
                        "error.servidor.inesperado", "server", idioma), HttpStatus.INTERNAL_SERVER_ERROR, idioma);
            }
        };
    }

    /**
     * Cual de los dos topes de la base cortó la peticion (FIN-290), o null si ninguno. Se mira la
     * cadena de causas y no el tipo que llega, porque Spring envuelve la excepcion de R2DBC distinto
     * segun el camino (con o sin transaccion). Solo afecta al log: la respuesta es la misma.
     */
    private static String motivoDeLaBase(Throwable ex) {
        for (Throwable causa = ex; causa != null; causa = causa.getCause()) {
            if (causa instanceof R2dbcException r2dbc && "57014".equals(r2dbc.getSqlState())) {
                return "sentencia cortada por statement_timeout";
            }
            if (causa instanceof R2dbcTimeoutException && causa.getCause() instanceof TimeoutException) {
                return "sin conexion libre del pool en max-acquire-time";
            }
        }
        return null;
    }

    /**
     * Las IllegalArgumentException del dominio llevan una clave como mensaje. Una sin clave conocida
     * (de una libreria, o un texto que quedo sin convertir) sale generica y su mensaje va al log.
     */
    private ErrorResponse argumentoInvalido(IllegalArgumentException iae, Locale idioma) {
        String mensaje = iae.getMessage();
        if (mensaje != null) {
            List<Object> argumentos = iae instanceof ArgumentoInvalidoException a ? a.argumentos() : List.of();
            String texto = textos.texto(mensaje, argumentos, idioma);
            if (!texto.equals(mensaje)) {
                return new ErrorResponse(List.of(
                        ErrorDetail.of(ErrorCodes.INVALID_ARGUMENT.getCode(), texto, "parameter")));
            }
        }
        log.warn("Argumento invalido sin texto conocido: {}", mensaje);
        return single(ErrorCodes.INVALID_ARGUMENT, "error.peticion.argumento-invalido", "parameter", idioma);
    }

    private static HttpStatus statusDe(ErrorCategory categoria) {
        return switch (categoria) {
            case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
            case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case TOO_MANY_REQUESTS -> HttpStatus.TOO_MANY_REQUESTS;
            case UPSTREAM_FAILURE -> HttpStatus.BAD_GATEWAY;
        };
    }

    private ErrorResponse cuerpoDe(DomainException ex, Locale idioma) {
        return new ErrorResponse(ex.getErrors().stream()
                .map(error -> ErrorDetail.from(error, textos, idioma)).toList());
    }

    /**
     * Si falla el parametro completo, como el tamano del lote, se reporta solo eso: los errores de sus
     * elementos serian cientos de entradas por un unico problema, y el lote se rechaza igual.
     */
    private List<ErrorDetail> detallesDe(HandlerMethodValidationException ex, Locale idioma) {
        List<ParameterValidationResult> resultados = ex.getParameterValidationResults();
        List<ParameterValidationResult> completos = resultados.stream()
                .filter(resultado -> resultado.getContainerIndex() == null)
                .toList();
        return (completos.isEmpty() ? resultados : completos).stream()
                .flatMap(resultado -> detallesDe(resultado, idioma))
                .toList();
    }

    /**
     * Un elemento de una lista lleva su indice: los campos del record salen como [3].amount y el
     * elemento entero, si es nulo, como [3]. Lo que se valida sobre el parametro completo sale como
     * body si es el cuerpo, o con el nombre del parametro.
     */
    private Stream<ErrorDetail> detallesDe(ParameterValidationResult resultado, Locale idioma) {
        Integer indice = resultado.getContainerIndex();
        String elemento = indice == null ? null : "[" + indice + "]";
        if (resultado instanceof ParameterErrors errores) {
            return errores.getAllErrors().stream().map(error -> validacion(error.getDefaultMessage(),
                    error instanceof FieldError fe ? prefijo(elemento) + fe.getField() : elemento, idioma));
        }
        MethodParameter parametro = resultado.getMethodParameter();
        String campo = elemento != null ? elemento
                : parametro.hasParameterAnnotation(RequestBody.class) ? "body" : parametro.getParameterName();
        return resultado.getResolvableErrors().stream()
                .map(error -> validacion(error.getDefaultMessage(), campo, idioma));
    }

    private static String prefijo(String elemento) {
        return elemento == null ? "" : elemento + ".";
    }

    /** El mensaje de una constraint es la clave del texto: se resuelve en el idioma de la peticion. */
    private ErrorDetail validacion(String clave, String field, Locale idioma) {
        return ErrorDetail.of(ErrorCodes.VALIDATION_ERROR.getCode(), textos.texto(clave, List.of(), idioma), field);
    }

    private ErrorResponse single(ErrorCodes code, String clave, String field, Locale idioma) {
        return new ErrorResponse(List.of(
                ErrorDetail.of(code.getCode(), textos.texto(clave, List.of(), idioma), field)));
    }

    /** Retry-After va en segundos enteros: lo que falta redondeado hacia arriba, y 1 como minimo. */
    private static long segundosDe(Duration espera) {
        long segundos = espera.toSeconds() + (espera.toNanosPart() > 0 ? 1 : 0);
        return Math.max(1, segundos);
    }

    private Mono<ServerResponse> respond(ErrorResponse errorResponse, HttpStatus status, Locale idioma) {
        return respond(errorResponse, status, idioma, null);
    }

    private Mono<ServerResponse> respond(ErrorResponse errorResponse, HttpStatus status, Locale idioma,
            Long retryAfter) {
        return Mono.fromCallable(() -> objectMapper.writeValueAsString(errorResponse))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(body -> {
                    ServerResponse.BodyBuilder respuesta = ServerResponse.status(status)
                            .contentType(MediaType.APPLICATION_JSON);
                    if (retryAfter != null) {
                        respuesta.header(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
                    }
                    return respuesta.body(BodyInserters.fromValue(body));
                })
                .onErrorResume(e -> {
                    log.error("Error serializando la respuesta de error", e);
                    return ServerResponse.status(HttpStatus.INTERNAL_SERVER_ERROR)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(BodyInserters.fromValue(
                                    Map.of("errors", List.of(Map.of(
                                            "code", ErrorCodes.INTERNAL_SERVER_ERROR.getCode(),
                                            "description", textos.texto("error.servidor.inesperado", List.of(), idioma),
                                            "field", "server")))));
                });
    }
}
