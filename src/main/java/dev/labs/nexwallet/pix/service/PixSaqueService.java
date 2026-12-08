package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.pix.dto.CreatePixSaqueDTO;
import dev.labs.nexwallet.pix.enums.PixSaqueType;
import dev.labs.nexwallet.pix.model.PixSaque;
import dev.labs.nexwallet.pix.repository.PixSaqueRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class PixSaqueService {

    private final PixSaqueRepository pixSaqueRepository;
    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    public PixSaque execute(CreatePixSaqueDTO dto) {
        Account account = findAccountService.getById(dto.accountId());
        Account merchantAccount = findAccountService.getById(dto.merchantAccountId());

        BigDecimal totalAmount = resolveTotalAmount(dto);

        if (account.getBalance().compareTo(totalAmount) < 0) {
            throw new InsufficientFundsException("Insufficient funds for PIX saque");
        }

        BigDecimal merchantReceiveAmount = resolveMerchantReceiveAmount(dto, totalAmount);
        String description = "PIX " + dto.type().name() + " via merchant #" + dto.merchantAccountId();

        accountFundsService.subtractFunds(dto.accountId(), totalAmount);
        accountFundsService.addFunds(dto.merchantAccountId(), merchantReceiveAmount);

        createTransactionService.create(new CreateTransactionDTO(account, TransactionTypeEnum.DEBIT, totalAmount, description));

        PixSaque pixSaque = new PixSaque();
        pixSaque.setAccount(account);
        pixSaque.setType(dto.type());
        pixSaque.setTotalAmount(totalAmount);
        pixSaque.setWithdrawalAmount(dto.withdrawalAmount());
        pixSaque.setMerchantAccountId(merchantAccount.getId());

        return pixSaqueRepository.save(pixSaque);
    }

    private BigDecimal resolveTotalAmount(CreatePixSaqueDTO dto) {
        if (dto.type() == PixSaqueType.SAQUE) {
            return dto.withdrawalAmount();
        }

        if (dto.purchaseAmount() == null) {
            throw new IllegalArgumentException("Purchase amount is required for TROCO operations");
        }

        return dto.purchaseAmount().add(dto.withdrawalAmount());
    }

    private BigDecimal resolveMerchantReceiveAmount(CreatePixSaqueDTO dto, BigDecimal totalAmount) {
        if (dto.type() == PixSaqueType.SAQUE) {
            return totalAmount;
        }
        return totalAmount.subtract(dto.withdrawalAmount());
    }
}
