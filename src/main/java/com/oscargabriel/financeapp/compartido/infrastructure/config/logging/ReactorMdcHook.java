package com.oscargabriel.financeapp.compartido.infrastructure.config.logging;

import org.reactivestreams.Subscription;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import reactor.core.CoreSubscriber;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Operators;
import reactor.util.context.Context;

/**
 * En WebFlux el MDC de SLF4J no se propaga entre hilos: una peticion puede cambiar de scheduler
 * (boundedElastic, parallel) y el requestId desapareceria. Este hook copia el Reactor Context al
 * MDC en cada evento del pipeline.
 */
@Component
public class ReactorMdcHook {

    private static final String HOOK_KEY = "mdc";

    @PostConstruct
    public void contextOperatorHook() {
        // Reset primero: evita hooks duplicados si el contexto de Spring se reinicia.
        Hooks.resetOnEachOperator(HOOK_KEY);
        Hooks.onEachOperator(HOOK_KEY, Operators.lift((sc, actual) -> new MdcSubscriber<>(actual)));
    }

    static class MdcSubscriber<T> implements CoreSubscriber<T> {

        private final CoreSubscriber<? super T> actual;

        MdcSubscriber(CoreSubscriber<? super T> actual) {
            this.actual = actual;
        }

        @Override
        public void onSubscribe(Subscription s) {
            ejecutarConMdc(() -> actual.onSubscribe(s));
        }

        @Override
        public void onNext(T t) {
            ejecutarConMdc(() -> actual.onNext(t));
        }

        @Override
        public void onError(Throwable t) {
            ejecutarConMdc(() -> actual.onError(t));
        }

        @Override
        public void onComplete() {
            ejecutarConMdc(actual::onComplete);
        }

        @Override
        public Context currentContext() {
            return actual.currentContext();
        }

        private void ejecutarConMdc(Runnable accion) {
            Object requestId = actual.currentContext().getOrDefault(LoggingFilter.REQUEST_ID, null);
            if (requestId == null) {
                accion.run();
                return;
            }
            String previo = MDC.get(LoggingFilter.REQUEST_ID);
            MDC.put(LoggingFilter.REQUEST_ID, String.valueOf(requestId));
            try {
                accion.run();
            } finally {
                if (previo == null) {
                    MDC.remove(LoggingFilter.REQUEST_ID);
                } else {
                    MDC.put(LoggingFilter.REQUEST_ID, previo);
                }
            }
        }
    }
}
