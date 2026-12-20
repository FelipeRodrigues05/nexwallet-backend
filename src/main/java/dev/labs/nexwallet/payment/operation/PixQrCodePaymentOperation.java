package dev.labs.nexwallet.payment.operation;

import dev.labs.nexwallet.pix.service.PayPixQrCodeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PixQrCodePaymentOperation implements ReleasableOperation<PixQrCodePaymentOperation.Request> {

    public static final String NAME = "PIX_QRCODE_PAYMENT";

    private final PayPixQrCodeService payPixQrCodeService;

    /** The path and query parameters of POST /pix/qrcode/{id}/pay; amount only for open-value codes. */
    public record Request(String qrCodeId, Long payerAccountId, BigDecimal amount) {
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Class<Request> payloadType() {
        return Request.class;
    }

    @Override
    public OperationResult execute(Request payload) {
        BigDecimal paid = payPixQrCodeService.pay(payload.payerAccountId(), payload.qrCodeId(), payload.amount());
        return OperationResult.ok(Map.of("paid", paid));
    }
}
