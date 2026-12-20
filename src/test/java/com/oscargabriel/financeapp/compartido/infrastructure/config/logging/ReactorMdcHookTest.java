package com.oscargabriel.financeapp.compartido.infrastructure.config.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.reactivestreams.Subscription;
import org.slf4j.MDC;

import com.oscargabriel.financeapp.compartido.infrastructure.config.logging.ReactorMdcHook.MdcSubscriber;

import reactor.core.CoreSubscriber;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Operators;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;
import reactor.util.context.Context;

class ReactorMdcHookTest {

    private static final String REQUEST_ID = "requestId";

    @AfterEach
    void limpiarMdc() {
        MDC.clear();
    }

    @Test
    void propagaRequestIdEnTodasLasSenalesYLoLimpiaAlTerminar() {
        CapturandoMdc captor = new CapturandoMdc(Context.of(REQUEST_ID, "req-123"));
        MdcSubscriber<String> subscriber = new MdcSubscriber<>(captor);
        Subscription sub = Operators.emptySubscription();

        subscriber.onSubscribe(sub);
        assertThat(captor.enOnSubscribe).isEqualTo("req-123");
        assertThat(MDC.get(REQUEST_ID)).isNull();

        subscriber.onNext("valor");
        assertThat(captor.enOnNext).isEqualTo("req-123");
        assertThat(MDC.get(REQUEST_ID)).isNull();

        subscriber.onError(new IllegalStateException("fallo"));
        assertThat(captor.enOnError).isEqualTo("req-123");
        assertThat(MDC.get(REQUEST_ID)).isNull();

        subscriber.onComplete();
        assertThat(captor.enOnComplete).isEqualTo("req-123");
        assertThat(MDC.get(REQUEST_ID)).isNull();
    }

    @Test
    void cuandoNoHayRequestIdEnElContextoNoModificaElMdc() {
        MDC.put("otra", "valor-previo");
        CapturandoMdc captor = new CapturandoMdc(Context.of("otraClave", "secreto"));
        MdcSubscriber<String> subscriber = new MdcSubscriber<>(captor);

        subscriber.onNext("valor");

        assertThat(captor.enOnNext).isNull();
        assertThat(captor.mapaEnOnNext).containsEntry("otra", "valor-previo")
                .doesNotContainKey("otraClave");
        assertThat(MDC.get("otra")).isEqualTo("valor-previo");
    }

    @Test
    void preservaValorPrevioAnidadoEnMdcAlTerminarLaSenal() {
        MDC.put(REQUEST_ID, "externo");
        CapturandoMdc captor = new CapturandoMdc(Context.of(REQUEST_ID, "interno"));
        MdcSubscriber<String> subscriber = new MdcSubscriber<>(captor);

        subscriber.onNext("valor");

        assertThat(captor.enOnNext).isEqualTo("interno");
        assertThat(MDC.get(REQUEST_ID)).isEqualTo("externo");
    }

    @Test
    void ignoraOtrasClavesStringDelContexto() {
        CapturandoMdc captor = new CapturandoMdc(Context.of(
                REQUEST_ID, "req-123",
                "token", "secreto",
                "userId", "u-1"));
        MdcSubscriber<String> subscriber = new MdcSubscriber<>(captor);

        subscriber.onNext("valor");

        assertThat(captor.mapaEnOnNext)
                .containsExactlyInAnyOrderEntriesOf(Map.of(REQUEST_ID, "req-123"));
    }

    @Test
    void registraElHookYPropagaRequestIdEntreHilos() {
        new ReactorMdcHook().contextOperatorHook();
        AtomicReference<String> vistoEnOtroHilo = new AtomicReference<>();

        StepVerifier.create(Mono.just("dato")
                        .publishOn(Schedulers.boundedElastic())
                        .doOnNext(ignored -> vistoEnOtroHilo.set(MDC.get(REQUEST_ID)))
                        .contextWrite(Context.of(REQUEST_ID, "req-hilo")))
                .expectNext("dato")
                .verifyComplete();

        assertThat(vistoEnOtroHilo.get()).isEqualTo("req-hilo");
    }

    private static final class CapturandoMdc implements CoreSubscriber<String> {

        private final Context context;
        private String enOnSubscribe;
        private String enOnNext;
        private String enOnError;
        private String enOnComplete;
        private Map<String, String> mapaEnOnNext;

        private CapturandoMdc(Context context) {
            this.context = context;
        }

        @Override
        public Context currentContext() {
            return context;
        }

        @Override
        public void onSubscribe(Subscription s) {
            enOnSubscribe = MDC.get(REQUEST_ID);
        }

        @Override
        public void onNext(String t) {
            enOnNext = MDC.get(REQUEST_ID);
            mapaEnOnNext = MDC.getCopyOfContextMap();
        }

        @Override
        public void onError(Throwable t) {
            enOnError = MDC.get(REQUEST_ID);
        }

        @Override
        public void onComplete() {
            enOnComplete = MDC.get(REQUEST_ID);
        }
    }
}
