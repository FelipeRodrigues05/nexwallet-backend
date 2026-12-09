package dev.labs.nexwallet.savings.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.common.exception.InvalidAccountException;
import dev.labs.nexwallet.savings.dto.CreateSavingsBoxDTO;
import dev.labs.nexwallet.savings.model.SavingsBox;
import dev.labs.nexwallet.savings.repository.SavingsBoxRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class CreateSavingsBoxService {

    private static final Logger log = LoggerFactory.getLogger(CreateSavingsBoxService.class);

    private final SavingsBoxRepository savingsBoxRepository;
    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    @Transactional
    public SavingsBox create(CreateSavingsBoxDTO data) {
        Account account = findAccountService.getById(data.accountId());
        requireActive(account);

        SavingsBox box = new SavingsBox();
        box.setAccount(account);
        box.setName(data.name());
        box.setImageUrl(data.imageUrl());
        box.setBalance(BigDecimal.ZERO);

        if (data.initialAmount() != null) {
            accountFundsService.subtractFunds(account.getId(), data.initialAmount());
            createTransactionService.create(new CreateTransactionDTO(account, TransactionTypeEnum.DEBIT, data.initialAmount(), "SAVINGS BOX: " + data.name()));
            box.setBalance(data.initialAmount());
        }

        SavingsBox saved = savingsBoxRepository.save(box);
        log.info("Savings box created: accountId={} name='{}' id={}", data.accountId(), data.name(), saved.getId());
        return saved;
    }

    private void requireActive(Account account) {
        if (account.getStatus() != AccountStatusEnum.ACTIVE) {
            throw new InvalidAccountException("Account is not active.");
        }
    }
}
