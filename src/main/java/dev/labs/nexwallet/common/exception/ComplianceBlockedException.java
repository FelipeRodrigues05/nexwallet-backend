package dev.labs.nexwallet.common.exception;

import dev.labs.nexwallet.account.screening.ComplianceScreeningClient.ScreeningDecision;

/** The compliance-engine refused a money movement. */
public abstract class ComplianceBlockedException extends RuntimeException {

    private final transient ScreeningDecision decision;

    protected ComplianceBlockedException(String message, ScreeningDecision decision) {
        super(message);
        this.decision = decision;
    }

    public ScreeningDecision getDecision() {
        return decision;
    }
}
