package dev.labs.nexwallet.common.exception;

import dev.labs.nexwallet.account.screening.ComplianceScreeningClient.ScreeningDecision;

/**
 * Risk score in the manual-review band: the movement is refused for now and a case is
 * open for a compliance analyst. Endpoints that go through the payment executor keep the
 * request and run it once the case is approved; elsewhere, retrying it after approval succeeds.
 */
public class MovementUnderReviewException extends ComplianceBlockedException {
    public MovementUnderReviewException(ScreeningDecision decision) {
        super(("Transaction held for compliance review (risk score %d, case %s). "
                + "Try again once it has been approved.").formatted(decision.score(), decision.screeningId()), decision);
    }
}
