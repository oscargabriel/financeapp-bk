package <BASE_PACKAGE>.domain.exceptions;

import lombok.Getter;

import java.io.Serial;
import java.util.List;

/**
 * Domain error: carries what went wrong (category + errors), never the HTTP status.
 * WebExceptionHandler translates the category to a status and builds the response body.
 */
@Getter
public class DomainException extends RuntimeException {

  @Serial
  private static final long serialVersionUID = 1L;

  private final ErrorCategory category;

  private final List<DomainError> errors;

  /** Single error — standard case. */
  public DomainException(ErrorCategory category, ErrorCodes errorCode,
      String description, String field) {
    super(description);
    this.category = category;
    this.errors = List.of(DomainError.of(errorCode.getCode(), description, field));
  }

  /**
   * Single error wrapping a root cause.
   * Use this when catching a low-level exception — preserves the stack trace for debugging.
   */
  public DomainException(ErrorCategory category, ErrorCodes errorCode,
      String description, String field, Throwable cause) {
    super(description, cause);
    this.category = category;
    this.errors = List.of(DomainError.of(errorCode.getCode(), description, field));
  }

  /** Multiple errors — useful for batch validation that reports all failures at once. */
  public DomainException(ErrorCategory category, List<DomainError> errors) {
    super(errors.isEmpty() ? "Bad Request" : errors.get(0).description());
    this.category = category;
    this.errors = errors;
  }
}
