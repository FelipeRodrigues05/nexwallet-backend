package dev.labs.nexwallet.scheduling.service;

import dev.labs.nexwallet.common.utils.PageRequests;
import dev.labs.nexwallet.scheduling.dto.ScheduledPaymentResponseDTO;
import dev.labs.nexwallet.scheduling.enums.ScheduledPaymentStatus;
import dev.labs.nexwallet.scheduling.model.ScheduledPayment;
import dev.labs.nexwallet.scheduling.repository.ScheduledPaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FindScheduledPaymentService {

    private final ScheduledPaymentRepository scheduledPaymentRepository;

    public List<ScheduledPaymentResponseDTO> listByAccount(Long accountId, int page, int size) {
        return scheduledPaymentRepository.findByFromAccountId(accountId, PageRequests.of(page, size, PageRequests.NEWEST_FIRST)).stream()
                .map(ScheduledPaymentResponseDTO::new)
                .toList();
    }

    public void cancel(Long id, Long accountId) {
        ScheduledPayment payment = scheduledPaymentRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Scheduled payment not found: " + id));

        if (!payment.getFromAccountId().equals(accountId)) {
            throw new IllegalArgumentException("This payment does not belong to account: " + accountId);
        }

        if (payment.getStatus() != ScheduledPaymentStatus.PENDING) {
            throw new IllegalArgumentException("Cannot cancel a non-pending payment");
        }

        payment.setStatus(ScheduledPaymentStatus.CANCELLED);
        scheduledPaymentRepository.save(payment);
    }
}
