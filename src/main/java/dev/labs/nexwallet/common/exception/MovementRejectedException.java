package dev.labs.nexwallet.common.exception;

import dev.labs.nexwallet.account.screening.ComplianceScreeningClient.ScreeningDecision;

/** Risk score in the reject band: the movement is refused for good. */
public class MovementRejectedException extends ComplianceBlockedException {
    public MovementRejectedException(ScreeningDecision decision) {
        super("Transaction rejected by compliance (risk score %d)".formatted(decision.score()), decision);
    }
}
