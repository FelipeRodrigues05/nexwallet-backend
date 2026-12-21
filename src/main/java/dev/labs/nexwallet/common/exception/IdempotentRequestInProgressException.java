package dev.labs.nexwallet.common.exception;

/** A request with this Idempotency-Key is still being processed. */
public class IdempotentRequestInProgressException extends RuntimeException {
    public IdempotentRequestInProgressException(String message) {
        super(message);
    }
}
