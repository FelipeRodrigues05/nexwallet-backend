package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.service.SplitService;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.pix.enums.PixQrCodeType;
import dev.labs.nexwallet.pix.model.PixKey;
import dev.labs.nexwallet.pix.model.PixQrCode;
import dev.labs.nexwallet.pix.repository.PixQrCodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PayPixQrCodeService {

    private final PixQrCodeRepository pixQrCodeRepository;
    private final FindAccountService findAccountService;
    private final SplitService splitService;
    private final FindPixKeyService findPixKeyService;
    private final PixLimitService pixLimitService;

    @Transactional
    public BigDecimal pay(Long payerAccountId, String qrCodeId, BigDecimal openAmount) {
        PixQrCode qrCode = pixQrCodeRepository.findByIdAndActiveTrue(qrCodeId)
                .orElseThrow(() -> new IllegalArgumentException("QR Code not found or expired"));

        if (qrCode.getType() == PixQrCodeType.DYNAMIC
                && qrCode.getExpiresAt() != null
                && qrCode.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("QR Code not found or expired");
        }

        // Claimed before any money moves: of concurrent payments, only one gets the code.
        if (qrCode.getType() == PixQrCodeType.DYNAMIC && pixQrCodeRepository.consume(qrCodeId) == 0) {
            throw new IllegalArgumentException("QR Code was already used");
        }

        BigDecimal effectiveAmount = qrCode.getAmount() != null ? qrCode.getAmount() : openAmount;

        if (effectiveAmount == null) {
            throw new IllegalArgumentException("Amount must be provided for open-value QR codes");
        }

        pixLimitService.checkLimit(payerAccountId, effectiveAmount);

        PixKey pixKey = findPixKeyService.getByKey(qrCode.getPixKey());
        Account receiverAccount = pixKey.getAccount();
        Account payerAccount = findAccountService.getById(payerAccountId);

        String description = "PIX QR Code: " + qrCodeId;

        // A static code is paid many times: each payment gets its own reference.
        splitService.collect(ChargeType.PIX_QRCODE, qrCodeId, "QR-" + UUID.randomUUID(), payerAccount,
                receiverAccount, effectiveAmount, description, description);

        return effectiveAmount;
    }
}
