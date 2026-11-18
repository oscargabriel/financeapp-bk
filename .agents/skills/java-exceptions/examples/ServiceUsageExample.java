package <BASE_PACKAGE>.application.service;

// This file shows the patterns for throwing DomainException from reactive pipelines.
// It is NOT a deployable class — it's a reference showing how to use the exception structure
// correctly in Spring WebFlux (Mono/Flux) service methods.
// The service picks an ErrorCategory, never an HTTP status: WebExceptionHandler maps it.

import <BASE_PACKAGE>.domain.exceptions.DomainError;
import <BASE_PACKAGE>.domain.exceptions.DomainException;
import <BASE_PACKAGE>.domain.exceptions.ErrorCategory;
import <BASE_PACKAGE>.domain.exceptions.ErrorCodes;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

public class ServiceUsageExample {

  // ─────────────────────────────────────────────────────────────────────────
  // Pattern A: Wrapping an external failure with onErrorMap
  //
  // Use when an I/O call to another system can fail (HTTP API, broker, etc.).
  // Always pass the original exception as 'cause' — it's needed for debugging.
  // An internal technical failure (encryption, serialization) is not a domain error:
  // let it propagate and the handler's default case logs it and answers 500.
  // ─────────────────────────────────────────────────────────────────────────
  public Mono<Rate> fetchRate(String currency) {
    return rateClient.fetch(currency)
        .onErrorMap(e -> new DomainException(
            ErrorCategory.UPSTREAM_FAILURE,
            ErrorCodes.EXTERNAL_SERVICE_ERROR,
            "El servicio de tasas no está disponible",
            "currency",
            e));  // <-- pass 'e' as cause so the stack trace is preserved in logs
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Pattern B: Empty result as a domain error with switchIfEmpty
  //
  // Use when "no record found" is a business error (e.g., DB lookup by ID).
  // Mono.defer() ensures the exception is created lazily, only if switchIfEmpty fires.
  // ─────────────────────────────────────────────────────────────────────────
  public Mono<String> findById(String id) {
    return repository.findById(id)
        .switchIfEmpty(Mono.defer(() -> Mono.error(
            new DomainException(
                ErrorCategory.NOT_FOUND,
                ErrorCodes.DATA_NOT_FOUND,
                "No se encontró el registro con id: " + id,
                "id"))));
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Pattern C: Conditional error after retrieving a result
  //
  // Use when you need to validate the content of a successful result
  // (e.g., list is empty, value is out of range).
  // ─────────────────────────────────────────────────────────────────────────
  public Mono<List<String>> findByPeriod(String period) {
    return repository.findByPeriod(period)
        .flatMap(results -> results.isEmpty()
            ? Mono.error(new DomainException(
                ErrorCategory.INVALID_INPUT,
                ErrorCodes.DATA_EMPTY,
                "No hay datos para el periodo: " + period,
                "periodo"))
            : Mono.just(results));
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Pattern D: External service error with onErrorMap + predicate
  //
  // Use when checking external dependencies (DB, message bus, etc.).
  // The predicate `e -> !(e instanceof DomainException)` prevents double-wrapping
  // if a DomainException has already been thrown deeper in the chain, which would
  // replace its category.
  // ─────────────────────────────────────────────────────────────────────────
  public Mono<Boolean> checkBroker() {
    return performBrokerCheck()
        .onErrorMap(
            e -> !(e instanceof DomainException),
            e -> {
              log.warn("Broker check failed: {}", e.getMessage());
              return new DomainException(
                  ErrorCategory.UPSTREAM_FAILURE,
                  ErrorCodes.SERVICE_UNAVAILABLE,
                  "El broker no está disponible",
                  "broker");
              // Note: no cause passed here — this is an availability signal,
              // not a wrapped exception. The original error is already logged.
            });
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Pattern E: Explicit validation before starting the pipeline
  //
  // Use for synchronous input validation before entering the reactive chain.
  // This is the only valid use of `throw` — it's outside a reactive operator.
  // ─────────────────────────────────────────────────────────────────────────
  public Mono<String> process(String input) {
    if (input == null || input.isBlank()) {
      throw new DomainException(
          ErrorCategory.INVALID_INPUT,
          ErrorCodes.VALIDATION_ERROR,
          "El campo input es requerido",
          "input");
    }
    return Mono.just(input.trim());
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Pattern F: Batch validation — report all failures at once
  //
  // Use when validating multiple fields and you want to surface all errors
  // in a single response rather than one per request.
  // ─────────────────────────────────────────────────────────────────────────
  public Mono<Void> validateRequest(Request request) {
    List<DomainError> errors = new ArrayList<>();

    if (request.nombre() == null || request.nombre().isBlank()) {
      errors.add(DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(),
          "El nombre es requerido", "nombre"));
    }
    if (request.fecha() == null) {
      errors.add(DomainError.of(ErrorCodes.VALIDATION_ERROR.getCode(),
          "La fecha es requerida", "fecha"));
    }
    if (!errors.isEmpty()) {
      return Mono.error(new DomainException(ErrorCategory.INVALID_INPUT, errors));
    }
    return Mono.empty();
  }
}
