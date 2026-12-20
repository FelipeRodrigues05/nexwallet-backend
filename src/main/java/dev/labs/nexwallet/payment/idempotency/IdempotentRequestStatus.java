package dev.labs.nexwallet.payment.idempotency;

public enum IdempotentRequestStatus {
    /** Being executed right now; a concurrent copy of the request is refused. */
    PROCESSING,
    /** Executed; the stored response is replayed to retries. */
    COMPLETED,
    /** Held by the compliance-engine; executed by the bank if the analyst approves. */
    HELD,
    /** Rejected by the compliance-engine or its analyst. */
    REJECTED,
    /** Approved, but executing it later failed (balance changed, pre-approval expired...). */
    FAILED
}
