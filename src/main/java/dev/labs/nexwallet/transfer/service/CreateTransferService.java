package dev.labs.nexwallet.transfer.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.common.exception.InvalidAccountException;
import dev.labs.nexwallet.common.exception.InvalidTransferAccountTypeException;
import dev.labs.nexwallet.transfer.dto.CreateTransferDTO;
import dev.labs.nexwallet.transfer.enums.TransferStatusEnum;
import dev.labs.nexwallet.transfer.messaging.TransferPublisher;
import dev.labs.nexwallet.transfer.model.Transfer;
import dev.labs.nexwallet.transfer.repository.TransferRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CreateTransferService {

    private static final Logger log = LoggerFactory.getLogger(CreateTransferService.class);

    private final TransferRepository transferRepository;
    private final FindAccountService findAccountService;
    private final TransferPublisher transferPublisher;

    @Transactional
    public Transfer create(CreateTransferDTO data) {
        Account fromAccount = findAccountService.getById(data.fromAccount());
        Account toAccount   = findAccountService.getById(data.toAccount());

        if (fromAccount.getId().equals(toAccount.getId())) {
            throw new InvalidTransferAccountTypeException("Cannot transfer to the same account.");
        }
        if (fromAccount.getType() != AccountTypeEnum.CHECKING || toAccount.getType() != AccountTypeEnum.CHECKING) {
            throw new InvalidTransferAccountTypeException("You can only transfer if both accounts are CHECKING");
        }
        if (fromAccount.getStatus() != AccountStatusEnum.ACTIVE) {
            throw new InvalidAccountException("Source account is not active.");
        }
        if (toAccount.getStatus() != AccountStatusEnum.ACTIVE) {
            throw new InvalidAccountException("Destination account is not active.");
        }
        if (fromAccount.getBalance().compareTo(data.amount()) < 0) {
            throw new InsufficientFundsException("Insufficient funds for transfer");
        }

        Transfer transfer = new Transfer();
        transfer.setFromAccount(fromAccount);
        transfer.setToAccount(toAccount);
        transfer.setAmount(data.amount());
        transfer.setStatus(TransferStatusEnum.PENDING);
        if (data.description() != null) transfer.setDescription(data.description());

        Transfer saved = transferRepository.save(transfer);
        transferPublisher.publish(saved.getId());

        log.info("Transfer queued: id={} from={} to={} amount={}", saved.getId(), fromAccount.getId(), toAccount.getId(), data.amount());
        return saved;
    }
}
