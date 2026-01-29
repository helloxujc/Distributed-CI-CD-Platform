package edu.northeastern.cs7580.cicd.common.error;

/**
 * Represents a validation error produced during pipeline configuration validation.
 *
 * <p>This error carries:
 * <ul>
 *   <li>a stable machine-readable {@link #getCode() code} (recommended for tests and programmatic handling),</li>
 *   <li>a human-readable {@link #getMessage() message} (not intended to be stable across refactors).</li>
 * </ul>
 *
 * <p>Although this class extends {@link RuntimeException}, it can be used either:
 * <ul>
 *   <li>as a thrown exception to halt validation, or</li>
 *   <li>as a plain error object collected and returned (as done by {@code NeedsValidator}).</li>
 * </ul>
 *
 * <p>Callers should generally assert on {@code code} rather than exact message formatting.
 */
public class ValidationError extends RuntimeException {

    private final String code;

    private final String message;

    /**
     * Creates a new validation error.
     *
     * @param code stable identifier for the validation rule violated (e.g., {@code NEEDS_EMPTY})
     * @param message human-readable details about the error
     */
    public ValidationError(String code, String message) {
        super(message);
        this.code = code;
        this.message = message;
    }

    /**
     * Returns the stable error code.
     * @return the error code
     */
    public String getCode() {
        return code;
    }

    /**
     * Returns the human-readable error message.
     * @return the error message
     */
    @Override
    public String getMessage() {
        return message;
    }

}
