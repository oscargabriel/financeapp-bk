package com.oscargabriel.financeapp.compartido.infrastructure.config.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

@SpringJUnitConfig(ReactorMdcHook.class)
class LoggingFilterTest {

    private static final String REQUEST_ID = "requestId";

    private final LoggingFilter filter = new LoggingFilter();

    @Test
    void generaElRequestIdEnUnHiloNoBloqueante() {
        MockServerWebExchange exchange = exchange();

        StepVerifier.create(Mono.defer(() -> filter.filter(exchange, ignored -> Mono.empty()))
                        .subscribeOn(Schedulers.parallel()))
                .expectComplete()
                .verify(Duration.ofSeconds(5));

        assertThat(exchange.<String>getAttribute(REQUEST_ID)).isNotBlank();
    }

    @Test
    void dejaUnRequestIdUuidEnLosAtributosDelExchange() {
        MockServerWebExchange exchange = exchange();

        StepVerifier.create(filter.filter(exchange, chainThatCaptures(new AtomicReference<>())))
                .verifyComplete();

        assertThat(exchange.<String>getAttribute(REQUEST_ID)).isNotBlank();
        UUID requestId = UUID.fromString(exchange.getAttribute(REQUEST_ID));
        assertThat(requestId.version()).isEqualTo(4);
        assertThat(requestId.variant()).isEqualTo(2);
    }

    @Test
    void propagaElMismoRequestIdAlContextoReactivoDeLaCadena() {
        MockServerWebExchange exchange = exchange();
        AtomicReference<String> vistoAguasAbajo = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, chainThatCaptures(vistoAguasAbajo)))
                .verifyComplete();

        assertThat(vistoAguasAbajo.get())
                .isNotNull()
                .isEqualTo(exchange.getAttributes().get(REQUEST_ID));
    }

    @Test
    void generaUnRequestIdDistintoPorPeticion() {
        MockServerWebExchange primera = exchange();
        MockServerWebExchange segunda = exchange();

        StepVerifier.create(filter.filter(primera, chainThatCaptures(new AtomicReference<>())))
                .verifyComplete();
        StepVerifier.create(filter.filter(segunda, chainThatCaptures(new AtomicReference<>())))
                .verifyComplete();

        assertThat(primera.getAttributes().get(REQUEST_ID))
                .isNotEqualTo(segunda.getAttributes().get(REQUEST_ID));
    }

    @Test
    void incluyeElRequestIdEnUnLogDeBoundedElastic() {
        MockServerWebExchange exchange = exchange();
        Logger logger = (Logger) LoggerFactory.getLogger(LoggingFilterTest.class);
        ListAppender<ILoggingEvent> logs = new ListAppender<>() {
            @Override
            protected void append(ILoggingEvent event) {
                event.prepareForDeferredProcessing();
                super.append(event);
            }
        };
        logs.start();
        logger.addAppender(logs);

        try {
            StepVerifier.create(filter.filter(exchange, ignored -> Mono.just("Procesando la petición")
                            .publishOn(Schedulers.boundedElastic())
                            .doOnNext(logger::info)
                            .then()))
                    .expectComplete()
                    .verify(Duration.ofSeconds(5));

            assertThat(logs.list).singleElement().satisfies(event -> {
                assertThat(event.getThreadName()).startsWith("boundedElastic-");
                assertThat(event.getMDCPropertyMap())
                        .containsEntry(REQUEST_ID, exchange.getAttribute(REQUEST_ID));
            });
        } finally {
            logger.detachAppender(logs);
            logs.stop();
        }
    }

    @Test
    void noDejaRequestIdEnElMdcDelHiloInvocador() {
        MockServerWebExchange exchange = exchange();
        MDC.remove(REQUEST_ID);

        try {
            Mono<Void> pipeline = filter.filter(exchange, ignored -> Mono.empty());

            assertThat(MDC.get(REQUEST_ID)).isNull();

            StepVerifier.create(pipeline)
                    .verifyComplete();

            assertThat(MDC.get(REQUEST_ID)).isNull();
        } finally {
            MDC.remove(REQUEST_ID);
        }
    }

    @Test
    void soloPropagaRequestIdAlMdcEIgnoraOtrasClavesDelContexto() {
        MockServerWebExchange exchange = exchange();
        Logger logger = (Logger) LoggerFactory.getLogger(LoggingFilterTest.class);
        ListAppender<ILoggingEvent> logs = new ListAppender<>() {
            @Override
            protected void append(ILoggingEvent event) {
                event.prepareForDeferredProcessing();
                super.append(event);
            }
        };
        logs.start();
        logger.addAppender(logs);

        try {
            StepVerifier.create(filter.filter(exchange, ignored -> Mono.just("Procesando la petición")
                            .publishOn(Schedulers.boundedElastic())
                            .doOnNext(logger::info)
                            .contextWrite(ctx -> ctx.put("otraClave", "secreto"))
                            .then()))
                    .expectComplete()
                    .verify(Duration.ofSeconds(5));

            assertThat(logs.list).singleElement().satisfies(event -> assertThat(event.getMDCPropertyMap())
                    .containsEntry(REQUEST_ID, exchange.getAttribute(REQUEST_ID))
                    .doesNotContainKey("otraClave"));
        } finally {
            logger.detachAppender(logs);
            logs.stop();
        }
    }

    private static MockServerWebExchange exchange() {
        return MockServerWebExchange.from(MockServerHttpRequest.get("/api/status").build());
    }

    private static WebFilterChain chainThatCaptures(AtomicReference<String> destino) {
        return exchange -> Mono.deferContextual(ctx -> {
            destino.set(ctx.getOrDefault(REQUEST_ID, null));
            return Mono.empty();
        });
    }
}
