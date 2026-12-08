package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.pix.enums.PixQrCodeType;
import dev.labs.nexwallet.pix.model.PixKey;
import dev.labs.nexwallet.pix.model.PixQrCode;
import dev.labs.nexwallet.pix.repository.PixQrCodeRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PayPixQrCodeService {

    private final PixQrCodeRepository pixQrCodeRepository;
    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;
    private final FindPixKeyService findPixKeyService;
    private final PixLimitService pixLimitService;

    public BigDecimal pay(Long payerAccountId, String qrCodeId, BigDecimal openAmount) {
        PixQrCode qrCode = pixQrCodeRepository.findByIdAndActiveTrue(qrCodeId)
                .orElseThrow(() -> new IllegalArgumentException("QR Code not found or expired"));

        if (qrCode.getType() == PixQrCodeType.DYNAMIC
                && qrCode.getExpiresAt() != null
                && qrCode.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("QR Code not found or expired");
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

        accountFundsService.subtractFunds(payerAccountId, effectiveAmount);
        accountFundsService.addFunds(receiverAccount.getId(), effectiveAmount);

        createTransactionService.create(new CreateTransactionDTO(payerAccount, TransactionTypeEnum.DEBIT, effectiveAmount, description));
        createTransactionService.create(new CreateTransactionDTO(receiverAccount, TransactionTypeEnum.CREDIT, effectiveAmount, description));

        if (qrCode.getType() == PixQrCodeType.DYNAMIC) {
            qrCode.setActive(false);
            pixQrCodeRepository.save(qrCode);
        }

        return effectiveAmount;
    }
}
