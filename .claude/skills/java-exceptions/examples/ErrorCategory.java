package <BASE_PACKAGE>.domain.exceptions;

/**
 * Nature of a domain error; the web layer decides which HTTP status it maps to.
 * A new value forces a new case in WebExceptionHandler.statusOf(): the switch is exhaustive.
 */
public enum ErrorCategory {
  INVALID_INPUT,
  UNAUTHENTICATED,
  FORBIDDEN,
  NOT_FOUND,
  CONFLICT,
  UPSTREAM_FAILURE
}
