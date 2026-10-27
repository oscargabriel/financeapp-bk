// Depende de tipos de WebFlux (RouterFunction, ServerResponse): vive en infrastructure, no en domain.
package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.webflux.autoconfigure.error.AbstractErrorWebExceptionHandler;
import org.springframework.boot.webflux.error.ErrorAttributes;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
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

import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.dto.ErrorDetail;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.dto.ErrorResponse;
import com.oscargabriel.financeapp.compartido.infrastructure.config.ResourcesWebPropertiesConfig;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.ObjectMapper;

/**
 * Handler global de errores para WebFlux — la alternativa reactiva a @ControllerAdvice, que es
 * servlet-only. Todos los errores salen con el mismo JSON: {"errors":[{code, description, field}]}.
 *
 * Para agregar un tipo de excepcion: un case nuevo en el switch, SIEMPRE antes del default y
 * antes de su supertipo (el switch de patrones no admite un subtipo dominado).
 *
 * El @Import trae el bean WebProperties.Resources que exige el constructor: @WebFluxTest registra
 * este handler pero no las @Configuration del proyecto, y sin el import cada slice web tendria que
 * acordarse de importarlo.
 */
@Component
@Import(ResourcesWebPropertiesConfig.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class WebExceptionHandler extends AbstractErrorWebExceptionHandler {

    private final ObjectMapper objectMapper;

    public WebExceptionHandler(ErrorAttributes errorAttributes,
            WebProperties.Resources resources,
            ApplicationContext applicationContext,
            ServerCodecConfigurer configurer,
            ObjectMapper objectMapper) {
        super(errorAttributes, resources, applicationContext);
        setMessageWriters(configurer.getWriters());
        this.objectMapper = objectMapper;
    }

    @Override
    protected RouterFunction<ServerResponse> getRoutingFunction(ErrorAttributes errorAttributes) {
        return RouterFunctions.route(RequestPredicates.all(), this::renderErrorResponse);
    }

    private Mono<ServerResponse> renderErrorResponse(ServerRequest request) {
        Throwable ex = getError(request);

        return switch (ex) {
            case DomainException de -> respond(cuerpoDe(de), statusDe(de.getCategory()));

            case WebExchangeBindException bindEx -> {
                List<ErrorDetail> errors = bindEx.getBindingResult().getAllErrors().stream()
                        .map(err -> err instanceof FieldError fe
                                ? ErrorDetail.of(ErrorCodes.VALIDATION_ERROR.getCode(),
                                        fe.getDefaultMessage(), fe.getField())
                                : ErrorDetail.of(ErrorCodes.VALIDATION_ERROR.getCode(),
                                        err.getDefaultMessage(), "unknown"))
                        .toList();
                yield respond(new ErrorResponse(errors), HttpStatus.BAD_REQUEST);
            }

            // Validacion de metodo: constraints sobre el parametro, como el lote de movimientos.
            // Debe ir antes de ResponseStatusException, que es su supertipo.
            case HandlerMethodValidationException hmve ->
                    respond(new ErrorResponse(detallesDe(hmve)), HttpStatus.BAD_REQUEST);

            case ServerWebInputException swie -> {
                String description = swie.getReason() != null && !swie.getReason().isBlank()
                        ? swie.getReason()
                        : "Cuerpo de la peticion invalido";
                yield respond(single(ErrorCodes.JSON_PARSING_ERROR, description, "body"),
                        HttpStatus.BAD_REQUEST);
            }

            case NumberFormatException nfe -> {
                log.warn("Formato numerico invalido: {}", nfe.getMessage());
                yield respond(single(ErrorCodes.INVALID_NUMBER_FORMAT,
                        "Formato numerico invalido", "parameter"), HttpStatus.BAD_REQUEST);
            }

            case IllegalArgumentException iae -> respond(
                    single(ErrorCodes.INVALID_ARGUMENT, iae.getMessage(), "parameter"),
                    HttpStatus.BAD_REQUEST);

            // Debe ir despues de ServerWebInputException, que es su subtipo.
            case ResponseStatusException rse -> {
                HttpStatusCode status = rse.getStatusCode();
                if (status.value() == HttpStatus.NOT_FOUND.value()) {
                    yield respond(single(ErrorCodes.NOT_FOUND, "Recurso no encontrado", "request"),
                            HttpStatus.NOT_FOUND);
                }
                // El codec corta el cuerpo al pasar spring.codec.max-in-memory-size, antes de que
                // exista un DTO que validar: el cliente tiene que saber que es el tamano y no el contenido.
                if (status.value() == HttpStatus.CONTENT_TOO_LARGE.value()) {
                    yield respond(single(ErrorCodes.PAYLOAD_TOO_LARGE,
                            "El cuerpo supera el tamano maximo permitido; parte el lote en envios mas pequenos",
                            "body"), HttpStatus.CONTENT_TOO_LARGE);
                }
                log.warn("Peticion rechazada con status={}: {}", status.value(), rse.getReason());
                yield respond(single(ErrorCodes.VALIDATION_ERROR,
                        "La peticion no pudo ser procesada", "request"), HttpStatus.valueOf(status.value()));
            }

            // Agregar casos nuevos arriba de este default.
            default -> {
                log.error("Excepcion no manejada: {}", ex.getMessage(), ex);
                yield respond(single(ErrorCodes.INTERNAL_SERVER_ERROR,
                        "Ocurrio un error inesperado", "server"), HttpStatus.INTERNAL_SERVER_ERROR);
            }
        };
    }

    private static HttpStatus statusDe(ErrorCategory categoria) {
        return switch (categoria) {
            case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
            case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case UPSTREAM_FAILURE -> HttpStatus.BAD_GATEWAY;
        };
    }

    private static ErrorResponse cuerpoDe(DomainException ex) {
        return new ErrorResponse(ex.getErrors().stream().map(ErrorDetail::from).toList());
    }

    /**
     * Si falla el parametro completo, como el tamano del lote, se reporta solo eso: los errores de sus
     * elementos serian cientos de entradas por un unico problema, y el lote se rechaza igual.
     */
    private static List<ErrorDetail> detallesDe(HandlerMethodValidationException ex) {
        List<ParameterValidationResult> resultados = ex.getParameterValidationResults();
        List<ParameterValidationResult> completos = resultados.stream()
                .filter(resultado -> resultado.getContainerIndex() == null)
                .toList();
        return (completos.isEmpty() ? resultados : completos).stream()
                .flatMap(WebExceptionHandler::detallesDe)
                .toList();
    }

    /**
     * Un elemento de una lista lleva su indice: los campos del record salen como [3].amount y el
     * elemento entero, si es nulo, como [3]. Lo que se valida sobre el parametro completo sale como
     * body si es el cuerpo, o con el nombre del parametro.
     */
    private static Stream<ErrorDetail> detallesDe(ParameterValidationResult resultado) {
        Integer indice = resultado.getContainerIndex();
        String elemento = indice == null ? null : "[" + indice + "]";
        if (resultado instanceof ParameterErrors errores) {
            return errores.getAllErrors().stream().map(error -> validacion(error.getDefaultMessage(),
                    error instanceof FieldError fe ? prefijo(elemento) + fe.getField() : elemento));
        }
        MethodParameter parametro = resultado.getMethodParameter();
        String campo = elemento != null ? elemento
                : parametro.hasParameterAnnotation(RequestBody.class) ? "body" : parametro.getParameterName();
        return resultado.getResolvableErrors().stream().map(error -> validacion(error.getDefaultMessage(), campo));
    }

    private static String prefijo(String elemento) {
        return elemento == null ? "" : elemento + ".";
    }

    private static ErrorDetail validacion(String description, String field) {
        return ErrorDetail.of(ErrorCodes.VALIDATION_ERROR.getCode(), description, field);
    }

    private static ErrorResponse single(ErrorCodes code, String description, String field) {
        return new ErrorResponse(List.of(ErrorDetail.of(code.getCode(), description, field)));
    }

    private Mono<ServerResponse> respond(ErrorResponse errorResponse, HttpStatus status) {
        return Mono.fromCallable(() -> objectMapper.writeValueAsString(errorResponse))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(body -> ServerResponse.status(status)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(BodyInserters.fromValue(body)))
                .onErrorResume(e -> {
                    log.error("Error serializando la respuesta de error", e);
                    return ServerResponse.status(HttpStatus.INTERNAL_SERVER_ERROR)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(BodyInserters.fromValue(
                                    Map.of("errors", List.of(Map.of(
                                            "code", ErrorCodes.INTERNAL_SERVER_ERROR.getCode(),
                                            "description", "Ocurrio un error inesperado",
                                            "field", "server")))));
                });
    }
}
