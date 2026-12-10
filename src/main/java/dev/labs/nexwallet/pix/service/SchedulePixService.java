package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.common.utils.PageRequests;
import dev.labs.nexwallet.pix.dto.CreateScheduledPixDTO;
import dev.labs.nexwallet.pix.dto.ScheduledPixResponseDTO;
import dev.labs.nexwallet.pix.enums.ScheduledPixStatus;
import dev.labs.nexwallet.pix.model.ScheduledPix;
import dev.labs.nexwallet.pix.repository.ScheduledPixRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SchedulePixService {

    private final ScheduledPixRepository scheduledPixRepository;
    private final FindAccountService findAccountService;

    public ScheduledPix schedule(CreateScheduledPixDTO dto) {
        Account account = findAccountService.getById(dto.fromAccountId());

        if (account.getStatus() != AccountStatusEnum.ACTIVE) {
            throw new IllegalArgumentException("Account is not active");
        }

        if (!dto.scheduledDate().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Scheduled date must be in the future");
        }

        ScheduledPix scheduledPix = new ScheduledPix();
        scheduledPix.setFromAccount(account);
        scheduledPix.setPixKey(dto.pixKey());
        scheduledPix.setAmount(dto.amount());
        scheduledPix.setDescription(dto.description());
        scheduledPix.setScheduledDate(dto.scheduledDate());
        scheduledPix.setStatus(ScheduledPixStatus.PENDING);

        return scheduledPixRepository.save(scheduledPix);
    }

    public void cancel(Long id, Long accountId) {
        ScheduledPix scheduledPix = scheduledPixRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Scheduled PIX not found: " + id));

        if (!scheduledPix.getFromAccount().getId().equals(accountId)) {
            throw new IllegalArgumentException("Scheduled PIX does not belong to the specified account");
        }

        scheduledPix.setStatus(ScheduledPixStatus.CANCELLED);
        scheduledPixRepository.save(scheduledPix);
    }

    public List<ScheduledPixResponseDTO> listByAccount(Long accountId, int page, int size) {
        return scheduledPixRepository.findByFromAccountId(accountId, PageRequests.of(page, size, PageRequests.NEWEST_FIRST))
                .stream()
                .map(ScheduledPixResponseDTO::new)
                .toList();
    }
}
