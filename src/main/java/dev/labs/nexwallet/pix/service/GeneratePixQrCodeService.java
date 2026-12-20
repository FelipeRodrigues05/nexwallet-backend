package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.service.SplitService;
import org.springframework.transaction.annotation.Transactional;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.pix.dto.CreatePixQrCodeDTO;
import dev.labs.nexwallet.pix.enums.PixQrCodeType;
import dev.labs.nexwallet.pix.model.PixKey;
import dev.labs.nexwallet.pix.model.PixQrCode;
import dev.labs.nexwallet.pix.repository.PixQrCodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GeneratePixQrCodeService {

    private final PixQrCodeRepository pixQrCodeRepository;
    private final FindAccountService findAccountService;
    private final FindPixKeyService findPixKeyService;
    private final SplitService splitService;

    @Transactional
    public PixQrCode generate(CreatePixQrCodeDTO dto) {
        Account account = findAccountService.getById(dto.accountId());

        if (account.getStatus() != AccountStatusEnum.ACTIVE) {
            throw new IllegalArgumentException("Account is not active");
        }

        PixKey pixKeyObj = findPixKeyService.getByKey(dto.pixKey());

        if (!pixKeyObj.getAccount().getId().equals(dto.accountId())) {
            throw new IllegalArgumentException("PIX key does not belong to the specified account");
        }

        String qrId = UUID.randomUUID().toString();
        String payload = "PIX:" + dto.pixKey()
                + "|" + (dto.amount() != null ? dto.amount() : "OPEN")
                + "|" + (dto.description() != null ? dto.description() : "")
                + "|" + qrId;

        LocalDateTime expiresAt = null;
        if (dto.type() == PixQrCodeType.DYNAMIC && dto.expiryMinutes() != null) {
            expiresAt = LocalDateTime.now().plusMinutes(dto.expiryMinutes());
        }

        PixQrCode qrCode = new PixQrCode();
        qrCode.setAccount(account);
        qrCode.setType(dto.type());
        qrCode.setPixKey(dto.pixKey());
        qrCode.setAmount(dto.amount());
        qrCode.setDescription(dto.description());
        qrCode.setPayload(payload);
        qrCode.setActive(true);
        qrCode.setExpiresAt(expiresAt);

        PixQrCode saved = pixQrCodeRepository.save(qrCode);
        splitService.saveRules(ChargeType.PIX_QRCODE, saved.getId(), dto.accountId(), dto.amount(), dto.splits());
        return saved;
    }

    public void deactivate(String qrCodeId, Long accountId) {
        PixQrCode qrCode = pixQrCodeRepository.findById(qrCodeId)
                .orElseThrow(() -> new IllegalArgumentException("QR Code not found: " + qrCodeId));

        if (!qrCode.getAccount().getId().equals(accountId)) {
            throw new IllegalArgumentException("QR Code does not belong to the specified account");
        }

        qrCode.setActive(false);
        pixQrCodeRepository.save(qrCode);
    }
}
