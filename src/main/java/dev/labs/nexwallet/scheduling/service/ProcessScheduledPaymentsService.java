package dev.labs.nexwallet.scheduling.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.common.utils.KeysetBatches;
import dev.labs.nexwallet.pix.dto.PixTransferDTO;
import dev.labs.nexwallet.pix.service.PixTransferService;
import dev.labs.nexwallet.scheduling.enums.ScheduledPaymentStatus;
import dev.labs.nexwallet.scheduling.model.ScheduledPayment;
import dev.labs.nexwallet.scheduling.repository.ScheduledPaymentRepository;
import dev.labs.nexwallet.transfer.dto.CreateTransferDTO;
import dev.labs.nexwallet.transfer.service.CreateTransferService;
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
public class ProcessScheduledPaymentsService {

    private static final Logger log = LoggerFactory.getLogger(ProcessScheduledPaymentsService.class);

    private final ScheduledPaymentRepository scheduledPaymentRepository;
    private final FindAccountService findAccountService;
    private final CreateTransferService createTransferService;
    private final PixTransferService pixTransferService;

    public void processToday() {
        LocalDate today = LocalDate.now();
        int processed = KeysetBatches.withoutTransaction(
                KeysetBatches.DEFAULT_BATCH_SIZE,
                lastId -> scheduledPaymentRepository.findByStatusAndScheduledDateLessThanEqualAndIdGreaterThanOrderByIdAsc(
                        ScheduledPaymentStatus.PENDING, today, lastId, Limit.of(KeysetBatches.DEFAULT_BATCH_SIZE)),
                ScheduledPayment::getId,
                this::processBatch
        );
        log.info("Processed {} scheduled payments", processed);
    }

    private void processBatch(List<ScheduledPayment> pendingPayments) {
        for (ScheduledPayment payment : pendingPayments) {
            try {
                switch (payment.getType()) {
                    case TRANSFER -> executeTransfer(payment);
                    case PIX -> executePixTransfer(payment);
                    case BOLETO -> failAsBoletoNotAutomated(payment);
                }
                payment.setStatus(ScheduledPaymentStatus.EXECUTED);
                payment.setExecutedAt(LocalDateTime.now());
            } catch (Exception error) {
                payment.setStatus(ScheduledPaymentStatus.FAILED);
                payment.setFailureReason(error.getMessage());
                log.warn("Scheduled payment id={} failed: {}", payment.getId(), error.getMessage());
            }
        }

        scheduledPaymentRepository.saveAll(pendingPayments);
    }

    private void executeTransfer(ScheduledPayment payment) {
        Account toAccount = findAccountService.getByNumber(payment.getTargetIdentifier());
        createTransferService.create(new CreateTransferDTO(
                payment.getFromAccountId(),
                toAccount.getId(),
                payment.getAmount(),
                payment.getDescription()
        ));
    }

    private void executePixTransfer(ScheduledPayment payment) {
        pixTransferService.transfer(new PixTransferDTO(
                payment.getFromAccountId(),
                payment.getTargetIdentifier(),
                payment.getAmount(),
                payment.getDescription()
        ));
    }

    private void failAsBoletoNotAutomated(ScheduledPayment payment) {
        log.info("Boleto scheduled payment id={} requires manual processing", payment.getId());
        throw new UnsupportedOperationException("Boleto payment requires manual processing");
    }
}
