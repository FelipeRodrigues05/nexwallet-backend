package dev.labs.nexwallet.common.exception;

/** The caller may not act on this account, user or endpoint. Mapped to 403. */
public class AccessForbiddenException extends RuntimeException {
    public AccessForbiddenException(String message) {
        super(message);
    }
}
