package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.common.utils.KeysetBatches;
import dev.labs.nexwallet.pix.enums.ScheduledPixStatus;
import dev.labs.nexwallet.pix.model.PixKey;
import dev.labs.nexwallet.pix.model.ScheduledPix;
import dev.labs.nexwallet.pix.repository.ScheduledPixRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProcessScheduledPixService {

    private static final Logger log = LoggerFactory.getLogger(ProcessScheduledPixService.class);

    private final ScheduledPixRepository scheduledPixRepository;
    private final FindPixKeyService findPixKeyService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    public void processToday() {
        LocalDate today = LocalDate.now();
        int processed = KeysetBatches.withoutTransaction(
                KeysetBatches.DEFAULT_BATCH_SIZE,
                lastId -> scheduledPixRepository.findByStatusAndScheduledDateLessThanEqualAndIdGreaterThanOrderByIdAsc(
                        ScheduledPixStatus.PENDING, today, lastId, Limit.of(KeysetBatches.DEFAULT_BATCH_SIZE)),
                ScheduledPix::getId,
                batch -> batch.forEach(this::executeSafely)
        );
        log.info("Processed {} scheduled PIX", processed);
    }

    private void executeSafely(ScheduledPix scheduledPix) {
        try {
            execute(scheduledPix);
        } catch (Exception exception) {
            log.warn("Failed to process scheduled PIX id={}: {}", scheduledPix.getId(), exception.getMessage());
            scheduledPix.setStatus(ScheduledPixStatus.FAILED);
            scheduledPixRepository.save(scheduledPix);
        }
    }

    private void execute(ScheduledPix scheduledPix) {
        Account fromAccount = scheduledPix.getFromAccount();
        PixKey pixKey = findPixKeyService.getByKey(scheduledPix.getPixKey());
        Account toAccount = pixKey.getAccount();

        String description = scheduledPix.getDescription() != null
                ? scheduledPix.getDescription()
                : "Scheduled PIX: " + scheduledPix.getPixKey();

        accountFundsService.subtractFunds(fromAccount.getId(), scheduledPix.getAmount());
        accountFundsService.addFunds(toAccount.getId(), scheduledPix.getAmount());

        createTransactionService.create(new CreateTransactionDTO(fromAccount, TransactionTypeEnum.DEBIT, scheduledPix.getAmount(), description));
        createTransactionService.create(new CreateTransactionDTO(toAccount, TransactionTypeEnum.CREDIT, scheduledPix.getAmount(), description));

        scheduledPix.setStatus(ScheduledPixStatus.EXECUTED);
        scheduledPix.setExecutedAt(LocalDateTime.now());
        scheduledPixRepository.save(scheduledPix);
    }
}
