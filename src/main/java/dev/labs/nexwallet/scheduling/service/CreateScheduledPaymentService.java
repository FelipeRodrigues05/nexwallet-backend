package dev.labs.nexwallet.scheduling.service;

import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.scheduling.dto.CreateScheduledPaymentDTO;
import dev.labs.nexwallet.scheduling.enums.ScheduledPaymentStatus;
import dev.labs.nexwallet.scheduling.model.ScheduledPayment;
import dev.labs.nexwallet.scheduling.repository.ScheduledPaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class CreateScheduledPaymentService {

    private final ScheduledPaymentRepository scheduledPaymentRepository;
    private final FindAccountService findAccountService;

    public ScheduledPayment schedule(CreateScheduledPaymentDTO dto) {
        findAccountService.getById(dto.fromAccountId());

        if (dto.scheduledDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Scheduled date must be today or in the future");
        }

        ScheduledPayment payment = new ScheduledPayment();
        payment.setFromAccountId(dto.fromAccountId());
        payment.setType(dto.type());
        payment.setAmount(dto.amount());
        payment.setTargetIdentifier(dto.targetIdentifier());
        payment.setDescription(dto.description());
        payment.setScheduledDate(dto.scheduledDate());
        payment.setStatus(ScheduledPaymentStatus.PENDING);

        return scheduledPaymentRepository.save(payment);
    }
}
