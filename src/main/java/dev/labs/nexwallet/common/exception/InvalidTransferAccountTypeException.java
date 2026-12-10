package dev.labs.nexwallet.common.exception;

public class InvalidTransferAccountTypeException extends RuntimeException {
    public InvalidTransferAccountTypeException(String message) {
        super(message);
    }
}
