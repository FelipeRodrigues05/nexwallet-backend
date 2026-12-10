package dev.labs.nexwallet.common.exception;

/**
 * The compliance-engine did not give a decision (down, timed out, unreadable answer).
 * The bank fails closed: the movement does not happen.
 */
public class ComplianceUnavailableException extends RuntimeException {
    public ComplianceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
