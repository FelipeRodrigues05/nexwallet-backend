package dev.labs.nexwallet.common.messaging;

/** Event types and their current payload versions. */
public final class EventTypes {

    public static final int CURRENT_VERSION = 1;

    /** Payload: {@code {"transactionId": long}}. Consumed by the transaction-worker. */
    public static final String TRANSACTION_REQUESTED = "transaction.requested";
    /** Payload: {@code {"transactionId": long}}. Consumed by the api. */
    public static final String TRANSACTION_COMPLETED = "transaction.completed";
    /** Payload: {@code {"transferId": long}}. Consumed by the transfer-worker. */
    public static final String TRANSFER_REQUESTED = "transfer.requested";
    /** Payload: {@code {"transferId": long}}. Consumed by the api. */
    public static final String TRANSFER_COMPLETED = "transfer.completed";

    // ─── Integration events on the nexwallet.events topic exchange (routing key = type) ───
    // Contract shared with the compliance-engine service (internal/events/events.go there).

    /** Payload: {@code {"userId": long, "createdAt": instant}}. */
    public static final String USER_CREATED = "user.created";
    /** Payload: {@code {"accountId", "userId", "openedAt", "balance", "version"}}. */
    public static final String ACCOUNT_OPENED = "account.opened";
    /**
     * Payload: {@code {"accountId", "userId", "accountOpenedAt", "amount" (signed), "balance",
     * "version", "transactionId" (nullable)}}. One per executed balance change.
     */
    public static final String ACCOUNT_BALANCE_CHANGED = "account.balance-changed";

    /** Screening request/reply with the compliance-engine (not through the outbox). */
    public static final String COMPLIANCE_SCREENING_REQUESTED = "compliance.screening-requested";
    public static final String COMPLIANCE_SCREENING_DECIDED = "compliance.screening-decided";

    /** Published by the compliance-engine; the api records them in the audit log. */
    public static final String COMPLIANCE_KYC_COMPLETED = "compliance.kyc-completed";
    public static final String COMPLIANCE_AML_FLAGGED = "compliance.aml-flagged";
    public static final String COMPLIANCE_AML_FLAG_REVIEWED = "compliance.aml-flag-reviewed";
    public static final String COMPLIANCE_TRANSACTION_HELD = "compliance.transaction-held";
    public static final String COMPLIANCE_TRANSACTION_REJECTED = "compliance.transaction-rejected";
    public static final String COMPLIANCE_REVIEW_DECIDED = "compliance.review-decided";

    private EventTypes() {
    }
}
