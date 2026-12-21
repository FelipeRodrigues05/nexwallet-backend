package dev.labs.nexwallet.payment.operation;

import dev.labs.nexwallet.boleto.dto.BoletoResponseDTO;
import dev.labs.nexwallet.boleto.dto.PayBoletoDTO;
import dev.labs.nexwallet.boleto.service.PayBoletoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BoletoPaymentOperation implements ReleasableOperation<PayBoletoDTO> {

    public static final String NAME = "BOLETO_PAYMENT";

    private final PayBoletoService payBoletoService;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Class<PayBoletoDTO> payloadType() {
        return PayBoletoDTO.class;
    }

    @Override
    public OperationResult execute(PayBoletoDTO payload) {
        return OperationResult.ok(new BoletoResponseDTO(payBoletoService.pay(payload)));
    }
}
