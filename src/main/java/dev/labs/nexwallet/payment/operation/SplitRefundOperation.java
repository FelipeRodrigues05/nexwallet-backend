package dev.labs.nexwallet.payment.operation;

import dev.labs.nexwallet.split.dto.SplitRefundDTO;
import dev.labs.nexwallet.split.dto.SplitRefundResponseDTO;
import dev.labs.nexwallet.split.service.SplitRefundService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** A refund of a split payment: held for review and released like any other payment. */
@Component
@RequiredArgsConstructor
public class SplitRefundOperation implements ReleasableOperation<SplitRefundDTO> {

    public static final String NAME = "SPLIT_REFUND";

    private final SplitRefundService splitRefundService;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Class<SplitRefundDTO> payloadType() {
        return SplitRefundDTO.class;
    }

    @Override
    public OperationResult execute(SplitRefundDTO payload) {
        return new OperationResult(201, SplitRefundResponseDTO.of(splitRefundService.refund(payload)));
    }
}
