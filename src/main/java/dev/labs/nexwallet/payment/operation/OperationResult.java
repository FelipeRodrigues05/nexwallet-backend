package dev.labs.nexwallet.payment.operation;

/** What an operation returns to the client: the HTTP status and the response body. */
public record OperationResult(int httpStatus, Object body) {

    public static OperationResult ok(Object body) {
        return new OperationResult(200, body);
    }
}
