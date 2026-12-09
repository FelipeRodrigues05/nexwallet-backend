package dev.labs.nexwallet.savings.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.common.exception.InvalidAccountException;
import dev.labs.nexwallet.savings.dto.SavingsBoxDepositDTO;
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

@Service
@RequiredArgsConstructor
public class SavingsBoxDepositService {

    private static final Logger log = LoggerFactory.getLogger(SavingsBoxDepositService.class);

    private final SavingsBoxRepository savingsBoxRepository;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;
    private final FindSavingsBoxService findSavingsBoxService;

    @Transactional
    public SavingsBox deposit(Long boxId, SavingsBoxDepositDTO data) {
        SavingsBox box = findSavingsBoxService.getById(boxId);
        Account account = box.getAccount();
        requireActive(account);

        accountFundsService.subtractFunds(account.getId(), data.amount());
        box.setBalance(box.getBalance().add(data.amount()));

        createTransactionService.create(new CreateTransactionDTO(account, TransactionTypeEnum.DEBIT, data.amount(), "SAVINGS BOX DEPOSIT: " + box.getName()));

        SavingsBox saved = savingsBoxRepository.save(box);
        log.info("Savings box deposit: boxId={} amount={}", boxId, data.amount());
        return saved;
    }

    private void requireActive(Account account) {
        if (account.getStatus() != AccountStatusEnum.ACTIVE) {
            throw new InvalidAccountException("Account is not active.");
        }
    }
}
