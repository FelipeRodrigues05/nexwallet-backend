package dev.labs.nexwallet.transfer.enums;

public enum TransferStatusEnum {
    PENDING, COMPLETED, FAILED,
    /** Held by the compliance-engine; queued again if the analyst approves the case. */
    HELD_FOR_REVIEW
}
