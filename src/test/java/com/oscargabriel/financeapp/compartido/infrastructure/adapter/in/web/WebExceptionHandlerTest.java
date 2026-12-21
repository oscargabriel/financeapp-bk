package com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.webflux.error.DefaultErrorAttributes;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.validation.MapBindingResult;
import org.springframework.validation.method.MethodValidationResult;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;

import com.oscargabriel.financeapp.compartido.support.TextosReales;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ArgumentoInvalidoException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DemasiadasPeticionesException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainError;
import com.oscargabriel.financeapp.compartido.domain.exceptions.DomainException;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCategory;
import com.oscargabriel.financeapp.compartido.domain.exceptions.ErrorCodes;
import com.oscargabriel.financeapp.compartido.infrastructure.adapter.in.web.dto.ErrorDetail;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.r2dbc.spi.R2dbcNonTransientResourceException;
import io.r2dbc.spi.R2dbcTimeoutException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cada case del switch y cada rama de detallesDe, fuera de Spring: el cableado real y el paso por
 * las cadenas de seguridad los cubre WebExceptionHandlerIT. Que ningun case quede dominado por su
 * supertipo lo garantiza el compilador; aqui se comprueba que cada subtipo sale con su propio code.
 */
class WebExceptionHandlerTest {

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private WebExceptionHandler handler;

    @BeforeEach
    void setUp() throws Exception {
        handler = handler(JSON);
    }

    @ParameterizedTest
    @CsvSource({
            "INVALID_INPUT, 400",
            "UNAUTHENTICATED, 401",
            "FORBIDDEN, 403",
            "NOT_FOUND, 404",
            "CONFLICT, 409",
            "UPSTREAM_FAILURE, 502"
    })
    void traduceLaCategoriaDeUnaDomainExceptionASuStatus(ErrorCategory categoria, int status) {
        var ex = new DomainException(categoria, ErrorCodes.NOT_FOUND, "No existe", "id");

        StepVerifier.create(manejar(ex))
                .assertNext(respuesta -> {
                    assertThat(respuesta.status().value()).isEqualTo(status);
                    assertThat(respuesta.errors()).containsExactly(
                            ErrorDetail.of("NOT_FOUND", "No existe", "id"));
                })
                .verifyComplete();
    }

    @Test
    void armaElCuerpoCompletoDeUnaDomainExceptionConVariosErroresYUnFieldNulo() {
        var ex = new DomainException(ErrorCategory.INVALID_INPUT, List.of(
                DomainError.of("VALIDATION_ERROR", "El monto debe ser positivo", "[0].amount"),
                DomainError.of("INSUFFICIENT_FUNDS", "Saldo insuficiente", null)));

        StepVerifier.create(manejar(ex))
                .assertNext(respuesta -> {
                    assertThat(respuesta.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(respuesta.cuerpo()).isEqualTo("{\"errors\":["
                            + "{\"code\":\"VALIDATION_ERROR\",\"description\":\"El monto debe ser positivo\","
                            + "\"field\":\"[0].amount\"},"
                            + "{\"code\":\"INSUFFICIENT_FUNDS\",\"description\":\"Saldo insuficiente\","
                            + "\"field\":null}]}");
                })
                .verifyComplete();
    }

    @Test
    void reportaUnNumberFormatExceptionConSuCodigoYNoConElDeSuSupertipo() {
        StepVerifier.create(manejar(new NumberFormatException("For input string: \"abc\"")))
                .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST,
                        ErrorDetail.of("INVALID_NUMBER_FORMAT", "Formato numerico invalido", "parameter")))
                .verifyComplete();
    }

    @Test
    void unIllegalArgumentExceptionConUnaClaveConocidaSaleConSuTexto() {
        StepVerifier.create(manejar(new IllegalArgumentException("error.peticion.numero-invalido")))
                .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST, ErrorDetail.of(
                        "INVALID_ARGUMENT", "Formato numerico invalido", "parameter")))
                .verifyComplete();
    }

    @Test
    void unIllegalArgumentExceptionConUnaClaveConocidaSaleEnElIdiomaDeLaPeticion() {
        StepVerifier.create(manejarEn(new IllegalArgumentException("error.peticion.numero-invalido"), "en"))
                .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST, ErrorDetail.of(
                        "INVALID_ARGUMENT", "Invalid number format", "parameter")))
                .verifyComplete();
    }

    @Test
    void unArgumentoInvalidoConArgumentosSaleConSuTextoCompleto() {
        StepVerifier.create(manejarEn(new ArgumentoInvalidoException("error.idioma.no-admitido", "fr"), "en"))
                .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST, ErrorDetail.of(
                        "INVALID_ARGUMENT", "Unsupported language: fr", "parameter")))
                .verifyComplete();
    }

    @Test
    void unIllegalArgumentExceptionSinClaveSaleGenericoYSinSuMensaje() {
        StepVerifier.create(manejarEn(new IllegalArgumentException("Index 4 out of bounds for length 2"), "en"))
                .assertNext(respuesta -> {
                    unico(respuesta, HttpStatus.BAD_REQUEST,
                            ErrorDetail.of("INVALID_ARGUMENT", "Invalid argument", "parameter"));
                    assertThat(respuesta.cuerpo()).doesNotContain("Index 4");
                })
                .verifyComplete();
    }

    @Test
    void unIllegalArgumentExceptionSinMensajeSaleGenerico() {
        StepVerifier.create(manejar(new IllegalArgumentException()))
                .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST,
                        ErrorDetail.of("INVALID_ARGUMENT", "Argumento invalido", "parameter")))
                .verifyComplete();
    }

    @Test
    void unaDomainExceptionSaleEnIngles() {
        var ex = new DomainException(ErrorCategory.NOT_FOUND, ErrorCodes.NOT_FOUND,
                "error.peticion.recurso-no-encontrado", "id");

        StepVerifier.create(manejarEn(ex, "en-US,en;q=0.9"))
                .assertNext(respuesta -> unico(respuesta, HttpStatus.NOT_FOUND,
                        ErrorDetail.of("NOT_FOUND", "Resource not found", "id")))
                .verifyComplete();
    }

    @Test
    void unaDomainExceptionDeOtraCategoriaSaleSinRetryAfter() {
        var ex = new DomainException(ErrorCategory.CONFLICT, ErrorCodes.DUPLICATE_RESOURCE, "Ya existe", "id");

        StepVerifier.create(manejar(ex))
                .assertNext(respuesta -> assertThat(respuesta.retryAfter()).isNull())
                .verifyComplete();
    }

    @Nested
    class DemasiadasPeticiones {

        private static final String CLAVE = "error.auth.demasiados-intentos";

        @Test
        void sale429ConElCuerpoComunYRetryAfterEnSegundos() {
            var ex = new DemasiadasPeticionesException(CLAVE, "email", Duration.ofSeconds(90));

            StepVerifier.create(manejar(ex))
                    .assertNext(respuesta -> {
                        unico(respuesta, HttpStatus.TOO_MANY_REQUESTS, ErrorDetail.of("TOO_MANY_REQUESTS",
                                "Demasiados intentos. Intenta de nuevo mas tarde", "email"));
                        assertThat(respuesta.retryAfter()).isEqualTo("90");
                    })
                    .verifyComplete();
        }

        @ParameterizedTest
        @CsvSource({
                "200, 1",
                "0, 1",
                "1000, 1",
                "1001, 2",
                "61200, 62"
        })
        void redondeaLosSegundosHaciaArribaConMinimoUno(long milisegundos, String esperado) {
            var ex = new DemasiadasPeticionesException(CLAVE, "email", Duration.ofMillis(milisegundos));

            StepVerifier.create(manejar(ex))
                    .assertNext(respuesta -> assertThat(respuesta.retryAfter()).isEqualTo(esperado))
                    .verifyComplete();
        }

        @Test
        void laDescripcionSaleEnIngles() {
            var ex = new DemasiadasPeticionesException(CLAVE, "email", Duration.ofSeconds(90));

            StepVerifier.create(manejarEn(ex, "en"))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.TOO_MANY_REQUESTS,
                            ErrorDetail.of("TOO_MANY_REQUESTS", "Too many attempts. Try again later", "email")))
                    .verifyComplete();
        }
    }

    @Test
    void unaCabeceraDeOtroIdiomaSaleEnEspanol() {
        var ex = new DomainException(ErrorCategory.NOT_FOUND, ErrorCodes.NOT_FOUND,
                "error.peticion.recurso-no-encontrado", "id");

        StepVerifier.create(manejarEn(ex, "fr-FR"))
                .assertNext(respuesta -> unico(respuesta, HttpStatus.NOT_FOUND,
                        ErrorDetail.of("NOT_FOUND", "Recurso no encontrado", "id")))
                .verifyComplete();
    }

    @Nested
    class ServerWebInput {

        @Test
        void noPublicaElReasonDeSpringSinoElTextoFijo() {
            StepVerifier.create(manejar(new ServerWebInputException("Falta el cuerpo")))
                    .assertNext(respuesta -> {
                        unico(respuesta, HttpStatus.BAD_REQUEST, ErrorDetail.of(
                                "JSON_PARSING_ERROR", "Cuerpo de la peticion invalido", "body"));
                        assertThat(respuesta.cuerpo()).doesNotContain("Falta el cuerpo");
                    })
                    .verifyComplete();
        }

        @Test
        void elTextoFijoSaleEnIngles() {
            StepVerifier.create(manejarEn(new ServerWebInputException("JSON decoding error: Unexpected token"), "en"))
                    .assertNext(respuesta -> {
                        unico(respuesta, HttpStatus.BAD_REQUEST, ErrorDetail.of(
                                "JSON_PARSING_ERROR", "Invalid request body", "body"));
                        assertThat(respuesta.cuerpo()).doesNotContain("Unexpected token");
                    })
                    .verifyComplete();
        }

        @Test
        void usaUnaDescripcionGenericaSinReason() {
            StepVerifier.create(manejar(new ServerWebInputException(null)))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST, ErrorDetail.of(
                            "JSON_PARSING_ERROR", "Cuerpo de la peticion invalido", "body")))
                    .verifyComplete();
        }

        @Test
        void usaUnaDescripcionGenericaConReasonEnBlanco() {
            StepVerifier.create(manejar(new ServerWebInputException("   ")))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST, ErrorDetail.of(
                            "JSON_PARSING_ERROR", "Cuerpo de la peticion invalido", "body")))
                    .verifyComplete();
        }
    }

    @Nested
    class ResponseStatus {

        @Test
        void un404SaleComoRecursoNoEncontrado() {
            StepVerifier.create(manejar(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.NOT_FOUND,
                            ErrorDetail.of("NOT_FOUND", "Recurso no encontrado", "request")))
                    .verifyComplete();
        }

        @Test
        void un413SaleConElCodigoDeTamano() {
            StepVerifier.create(manejar(new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE)))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.CONTENT_TOO_LARGE, ErrorDetail.of(
                            "PAYLOAD_TOO_LARGE",
                            "El cuerpo supera el tamano maximo permitido; parte el lote en envios mas pequenos",
                            "body")))
                    .verifyComplete();
        }

        @Test
        void otroStatusConservaElStatusYSaleComoValidacionDeLaPeticion() {
            var ex = new ResponseStatusException(HttpStatus.METHOD_NOT_ALLOWED, "metodo GET no soportado");

            StepVerifier.create(manejar(ex))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.METHOD_NOT_ALLOWED, ErrorDetail.of(
                            "VALIDATION_ERROR", "La peticion no pudo ser procesada", "request")))
                    .verifyComplete();
        }
    }

    /**
     * El 500 de siempre; solo cambia el log, que nombra el tope de la base que cortó la petición
     * (FIN-290). El motivo se deduce de la cadena de causas, porque Spring envuelve la excepción de
     * R2DBC en un tipo distinto según el camino.
     */
    @Nested
    class TopesDeLaBase {

        private ListAppender<ILoggingEvent> logs;

        @BeforeEach
        void capturarLogs() {
            logs = new ListAppender<>();
            logs.start();
            ((Logger) LoggerFactory.getLogger(WebExceptionHandler.class)).addAppender(logs);
        }

        @AfterEach
        void soltarLogs() {
            ((Logger) LoggerFactory.getLogger(WebExceptionHandler.class)).detachAppender(logs);
        }

        @Test
        void sinConexionDelPoolSinTransaccion() {
            var ex = new DataAccessResourceFailureException("Failed to obtain R2DBC Connection",
                    esperaAgotada());

            responde500(ex);

            assertThat(mensajeDelError()).contains("sin conexion libre del pool en max-acquire-time");
        }

        @Test
        void sinConexionDelPoolAlAbrirLaTransaccion() {
            var ex = new CannotCreateTransactionException("Could not open R2DBC transaction",
                    new DataAccessResourceFailureException("Failed to obtain R2DBC Connection", esperaAgotada()));

            responde500(ex);

            assertThat(mensajeDelError()).contains("sin conexion libre del pool en max-acquire-time");
        }

        @Test
        void sentenciaCortada() {
            var ex = new DataAccessResourceFailureException("executeMany; SQL [UPDATE ...]",
                    new R2dbcNonTransientResourceException("canceling statement due to statement timeout", "57014"));

            responde500(ex);

            assertThat(mensajeDelError()).contains("sentencia cortada por statement_timeout");
        }

        @Test
        void otroErrorDeLaBaseNoTieneMotivo() {
            var otroEstado = new DataAccessResourceFailureException("executeMany; SQL [UPDATE ...]",
                    new R2dbcNonTransientResourceException("connection failure", "08006"));
            var sinTimeout = new DataAccessResourceFailureException("Failed to obtain R2DBC Connection",
                    new R2dbcTimeoutException("Connection acquisition timed out after 5000ms"));

            responde500(otroEstado);
            responde500(sinTimeout);

            assertThat(logs.list).filteredOn(e -> e.getLevel() == Level.ERROR).hasSize(2)
                    .allSatisfy(e -> assertThat(e.getFormattedMessage())
                            .startsWith("Excepcion no manejada: ")
                            .doesNotContain("sin conexion libre").doesNotContain("statement_timeout"));
        }

        private R2dbcTimeoutException esperaAgotada() {
            return new R2dbcTimeoutException("Connection acquisition timed out after 5000ms",
                    new TimeoutException());
        }

        private void responde500(Throwable ex) {
            StepVerifier.create(manejar(ex))
                    .assertNext(respuesta -> {
                        unico(respuesta, HttpStatus.INTERNAL_SERVER_ERROR,
                                ErrorDetail.of("INTERNAL_SERVER_ERROR", "Ocurrio un error inesperado", "server"));
                        assertThat(respuesta.cuerpo()).doesNotContain("max-acquire-time")
                                .doesNotContain("statement_timeout");
                    })
                    .verifyComplete();
        }

        private String mensajeDelError() {
            return logs.list.stream().filter(e -> e.getLevel() == Level.ERROR)
                    .map(ILoggingEvent::getFormattedMessage).findFirst().orElseThrow();
        }
    }

    @Test
    void unaExcepcionNoManejadaSaleComo500SinElMensajeOriginal() {
        StepVerifier.create(manejar(new IllegalStateException("relation finance.users does not exist")))
                .assertNext(respuesta -> {
                    unico(respuesta, HttpStatus.INTERNAL_SERVER_ERROR,
                            ErrorDetail.of("INTERNAL_SERVER_ERROR", "Ocurrio un error inesperado", "server"));
                    assertThat(respuesta.cuerpo()).doesNotContain("finance.users");
                })
                .verifyComplete();
    }

    @Test
    void unaExcepcionNoManejadaSaleComo500GenericoEnInglesSinElMensajeOriginal() {
        StepVerifier.create(manejarEn(new IllegalStateException("relation finance.users does not exist"), "en"))
                .assertNext(respuesta -> {
                    unico(respuesta, HttpStatus.INTERNAL_SERVER_ERROR,
                            ErrorDetail.of("INTERNAL_SERVER_ERROR", "An unexpected error occurred", "server"));
                    assertThat(respuesta.cuerpo()).doesNotContain("finance.users");
                })
                .verifyComplete();
    }

    @Test
    void reportaLosErroresDeCampoYLosGlobalesDeUnWebExchangeBindException() throws Exception {
        var resultado = new MapBindingResult(new HashMap<>(), "account");
        resultado.rejectValue("name", "NotBlank", "El nombre es obligatorio");
        resultado.reject("CamposDeCredito", "El cupo y el corte van juntos");

        StepVerifier.create(manejar(new WebExchangeBindException(parametro(0), resultado)))
                .assertNext(respuesta -> {
                    assertThat(respuesta.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(respuesta.errors()).containsExactlyInAnyOrder(
                            ErrorDetail.of("VALIDATION_ERROR", "El nombre es obligatorio", "name"),
                            ErrorDetail.of("VALIDATION_ERROR", "El cupo y el corte van juntos", "unknown"));
                })
                .verifyComplete();
    }

    @Test
    void siFallaLaSerializacionRespondeUn500ConElCuerpoDeRespaldo() throws Exception {
        ObjectMapper roto = mock(ObjectMapper.class);
        when(roto.writeValueAsString(any())).thenThrow(new IllegalStateException("serializador roto"));

        StepVerifier.create(manejar(handler(roto), new IllegalArgumentException("monto invalido")))
                .assertNext(respuesta -> unico(respuesta, HttpStatus.INTERNAL_SERVER_ERROR,
                        ErrorDetail.of("INTERNAL_SERVER_ERROR", "Ocurrio un error inesperado", "server")))
                .verifyComplete();
    }

    @Nested
    class SaneamientoDeLogs {

        private ListAppender<ILoggingEvent> logs;

        @BeforeEach
        void capturarLogs() {
            logs = new ListAppender<>();
            logs.start();
            ((Logger) LoggerFactory.getLogger(WebExceptionHandler.class)).addAppender(logs);
        }

        @AfterEach
        void soltarLogs() {
            ((Logger) LoggerFactory.getLogger(WebExceptionHandler.class)).detachAppender(logs);
            logs.stop();
        }

        @Test
        void reemplazaSaltosDeLineaEnLosLogsDerivadosDeEntradaExterna() {
            List<Throwable> excepciones = List.of(
                    new ServerWebInputException("linea1\r\nlinea2"),
                    new NumberFormatException("123\r\n456"),
                    new ResponseStatusException(HttpStatus.METHOD_NOT_ALLOWED, "razon\ncon\rsaltos"),
                    new IllegalArgumentException("arg\r\nfalso"),
                    new IllegalStateException("error\ninesperado\rfinal"));

            for (Throwable ex : excepciones) {
                StepVerifier.create(manejar(ex))
                        .expectNextCount(1)
                        .verifyComplete();
            }

            assertThat(logs.list).hasSize(5).allSatisfy(event -> assertThat(event.getFormattedMessage())
                    .doesNotContain("\r")
                    .doesNotContain("\n"));
        }

        @Test
        void toleraMensajesNulosSinLanzarError() {
            List<Throwable> excepciones = List.of(
                    new ServerWebInputException(null),
                    new NumberFormatException(null),
                    new ResponseStatusException(HttpStatus.METHOD_NOT_ALLOWED),
                    new IllegalArgumentException(),
                    new IllegalStateException((String) null));

            for (Throwable ex : excepciones) {
                StepVerifier.create(manejar(ex))
                        .expectNextCount(1)
                        .verifyComplete();
            }

            assertThat(logs.list).hasSize(5);
        }
    }

    /**
     * Las excepciones se arman sobre los parametros de {@link #lote}: el primero es un cuerpo, como el
     * alta en lote, y el segundo un query param.
     */
    @Nested
    class ValidacionDeMetodo {

        @Test
        void unErrorDeCampoDeUnElementoLlevaSuIndice() throws Exception {
            var ex = validacion(erroresDeElemento(3, errores -> errores.rejectValue("amount", "Positive",
                    "El monto debe ser positivo")));

            StepVerifier.create(manejar(ex))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST,
                            ErrorDetail.of("VALIDATION_ERROR", "El monto debe ser positivo", "[3].amount")))
                    .verifyComplete();
        }

        @Test
        void unErrorDeObjetoDeUnElementoSaleConElIndiceSolo() throws Exception {
            var ex = validacion(erroresDeElemento(3, errores -> errores.reject("ReglasDeTransferencia",
                    "La cuenta destino es obligatoria")));

            StepVerifier.create(manejar(ex))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST,
                            ErrorDetail.of("VALIDATION_ERROR", "La cuenta destino es obligatoria", "[3]")))
                    .verifyComplete();
        }

        @Test
        void unElementoNuloSaleConElIndiceSolo() throws Exception {
            var ex = validacion(new ParameterValidationResult(parametro(0), null,
                    List.of(mensaje("El elemento no puede ser nulo")), List.of(), 3, null, (error, tipo) -> null));

            StepVerifier.create(manejar(ex))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST,
                            ErrorDetail.of("VALIDATION_ERROR", "El elemento no puede ser nulo", "[3]")))
                    .verifyComplete();
        }

        @Test
        void unErrorDeCampoSinIndiceSaleConElCampoSolo() throws Exception {
            var errores = new MapBindingResult(new HashMap<>(), "body");
            errores.rejectValue("amount", "Positive", "El monto debe ser positivo");
            var ex = validacion(new ParameterErrors(parametro(0), null, errores, null, null, null));

            StepVerifier.create(manejar(ex))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST,
                            ErrorDetail.of("VALIDATION_ERROR", "El monto debe ser positivo", "amount")))
                    .verifyComplete();
        }

        @Test
        void unErrorDelCuerpoCompletoSaleComoBodyYOcultaLosDeSusElementos() throws Exception {
            var delCuerpo = new ParameterValidationResult(parametro(0), List.of(),
                    List.of(mensaje("El lote admite hasta 500 movimientos")), null, null, null, (error, tipo) -> null);
            var deUnElemento = erroresDeElemento(3, errores -> errores.rejectValue("amount", "Positive",
                    "El monto debe ser positivo"));

            StepVerifier.create(manejar(validacion(delCuerpo, deUnElemento)))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST, ErrorDetail.of(
                            "VALIDATION_ERROR", "El lote admite hasta 500 movimientos", "body")))
                    .verifyComplete();
        }

        @Test
        void unErrorDeUnParametroQueNoEsElCuerpoSaleConSuNombre() throws Exception {
            var ex = validacion(new ParameterValidationResult(parametro(1), "",
                    List.of(mensaje("La moneda es obligatoria")), null, null, null, (error, tipo) -> null));

            StepVerifier.create(manejar(ex))
                    .assertNext(respuesta -> unico(respuesta, HttpStatus.BAD_REQUEST,
                            ErrorDetail.of("VALIDATION_ERROR", "La moneda es obligatoria", "moneda")))
                    .verifyComplete();
        }

        private ParameterErrors erroresDeElemento(int indice,
                java.util.function.Consumer<MapBindingResult> rechazos) throws Exception {
            var errores = new MapBindingResult(new HashMap<>(), "item");
            rechazos.accept(errores);
            return new ParameterErrors(parametro(0), new Object(), errores, List.of(), indice, null);
        }

        private HandlerMethodValidationException validacion(ParameterValidationResult... resultados)
                throws Exception {
            return new HandlerMethodValidationException(
                    MethodValidationResult.create(this, metodoLote(), List.of(resultados)));
        }

        private DefaultMessageSourceResolvable mensaje(String texto) {
            return new DefaultMessageSourceResolvable(null, null, texto);
        }
    }

    @SuppressWarnings("unused")
    private void lote(@RequestBody List<Object> movimientos, @RequestParam String moneda) {
    }

    private static Method metodoLote() throws NoSuchMethodException {
        return WebExceptionHandlerTest.class.getDeclaredMethod("lote", List.class, String.class);
    }

    private static MethodParameter parametro(int indice) throws NoSuchMethodException {
        var parametro = new MethodParameter(metodoLote(), indice);
        parametro.initParameterNameDiscovery(new DefaultParameterNameDiscoverer());
        return parametro;
    }

    private static void unico(Respuesta respuesta, HttpStatus status, ErrorDetail esperado) {
        assertThat(respuesta.status()).isEqualTo(status);
        assertThat(respuesta.errors()).containsExactly(esperado);
    }

    private Mono<Respuesta> manejar(Throwable ex) {
        return manejar(handler, ex, null);
    }

    private Mono<Respuesta> manejarEn(Throwable ex, String acceptLanguage) {
        return manejar(handler, ex, acceptLanguage);
    }

    private static Mono<Respuesta> manejar(WebExceptionHandler handler, Throwable ex) {
        return manejar(handler, ex, null);
    }

    private static Mono<Respuesta> manejar(WebExceptionHandler handler, Throwable ex, String acceptLanguage) {
        MockServerHttpRequest.BodyBuilder peticion = MockServerHttpRequest.post("/api/transactions");
        if (acceptLanguage != null) {
            peticion.header("Accept-Language", acceptLanguage);
        }
        var exchange = MockServerWebExchange.from(peticion.build());
        return handler.handle(exchange, ex)
                .then(Mono.defer(() -> exchange.getResponse().getBodyAsString()))
                .map(cuerpo -> new Respuesta(exchange.getResponse().getStatusCode(), errores(cuerpo), cuerpo,
                        exchange.getResponse().getHeaders().getFirst("Retry-After")));
    }

    private static WebExceptionHandler handler(ObjectMapper objectMapper) throws Exception {
        ServerCodecConfigurer configurer = ServerCodecConfigurer.create();
        var handler = new WebExceptionHandler(new DefaultErrorAttributes(), new WebProperties.Resources(),
                new StaticApplicationContext(), configurer, objectMapper, TextosReales.puerto());
        handler.setMessageReaders(configurer.getReaders());
        handler.afterPropertiesSet();
        return handler;
    }

    private static List<ErrorDetail> errores(String cuerpo) {
        JsonNode raiz = JSON.readTree(cuerpo);
        return raiz.get("errors").valueStream()
                .map(error -> ErrorDetail.of(error.get("code").asString(), error.get("description").asString(),
                        error.get("field").asString()))
                .toList();
    }

    private record Respuesta(HttpStatusCode status, List<ErrorDetail> errors, String cuerpo, String retryAfter) {
    }
}
