package com.oscargabriel.financeapp.compartido.infrastructure.config.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.server.WebFilter;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@SpringJUnitConfig(ReactorMdcHook.class)
class WebConfigTest {

    private static final String REQUEST_ID = "requestId";

    private final LoggingFilter loggingFilter = new LoggingFilter();
    private final WebFilter requestLogger = new WebConfig().requestLogger();

    @Test
    void registraLogsDebugSinQueryParamsYConRequestIdEnMdc() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/transactions?token=secreto&page=2").build());
        Logger logger = (Logger) LoggerFactory.getLogger(WebConfig.class);
        Level nivelPrevio = logger.getLevel();
        logger.setLevel(Level.DEBUG);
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
            StepVerifier.create(loggingFilter.filter(exchange, ex -> requestLogger.filter(ex, finalExchange -> {
                        finalExchange.getResponse().setStatusCode(HttpStatus.OK);
                        return Mono.empty();
                    })))
                    .expectComplete()
                    .verify(Duration.ofSeconds(5));

            String requestId = exchange.getAttribute(REQUEST_ID);
            assertThat(requestId).isNotBlank();
            assertThat(logs.list).hasSize(2).allSatisfy(event -> {
                assertThat(event.getFormattedMessage())
                        .doesNotContain("token=secreto")
                        .doesNotContain("?");
                assertThat(event.getMDCPropertyMap()).containsEntry(REQUEST_ID, requestId);
            });
            assertThat(logs.list.get(0).getFormattedMessage())
                    .isEqualTo(">> Request GET /api/transactions");
            assertThat(logs.list.get(1).getFormattedMessage())
                    .isEqualTo("<< Response 200 OK for /api/transactions");
        } finally {
            logger.detachAppender(logs);
            logger.setLevel(nivelPrevio);
            logs.stop();
        }
    }
}
