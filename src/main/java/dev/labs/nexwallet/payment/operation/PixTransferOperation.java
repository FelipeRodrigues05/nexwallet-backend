package dev.labs.nexwallet.payment.operation;

import dev.labs.nexwallet.pix.dto.PixTransferDTO;
import dev.labs.nexwallet.pix.service.PixTransferService;
import dev.labs.nexwallet.transfer.dto.TransferResponseDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PixTransferOperation implements ReleasableOperation<PixTransferDTO> {

    public static final String NAME = "PIX_TRANSFER";

    private final PixTransferService pixTransferService;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Class<PixTransferDTO> payloadType() {
        return PixTransferDTO.class;
    }

    @Override
    public OperationResult execute(PixTransferDTO payload) {
        return OperationResult.ok(new TransferResponseDTO(pixTransferService.transfer(payload)));
    }
}
