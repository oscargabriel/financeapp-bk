package com.oscargabriel.financeapp.compartido.support;

import org.junit.jupiter.api.Test;
import reactor.blockhound.BlockingOperationError;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

class BlockHoundTest {

	@Test
	void bloquearEnUnHiloNoBloqueableFalla() {
		Mono<Integer> bloqueante = Mono.fromCallable(() -> {
			Thread.sleep(1);
			return 1;
		}).subscribeOn(Schedulers.parallel());

		StepVerifier.create(bloqueante)
				.expectError(BlockingOperationError.class)
				.verify();
	}

	@Test
	void bloquearEnBoundedElasticEsValido() {
		Mono<Integer> bloqueante = Mono.fromCallable(() -> {
			Thread.sleep(1);
			return 1;
		}).subscribeOn(Schedulers.boundedElastic());

		StepVerifier.create(bloqueante)
				.expectNext(1)
				.verifyComplete();
	}
}
