package dev.labs.nexwallet.pix.service;

import java.math.BigDecimal;
import org.springframework.transaction.annotation.Transactional;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.common.utils.PageRequests;
import dev.labs.nexwallet.pix.dto.CreatePixDevolutionDTO;
import dev.labs.nexwallet.pix.dto.PixDevolutionResponseDTO;
import dev.labs.nexwallet.pix.enums.PixDevolutionStatus;
import dev.labs.nexwallet.pix.model.PixDevolution;
import dev.labs.nexwallet.pix.repository.PixDevolutionRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import dev.labs.nexwallet.transfer.model.Transfer;
import dev.labs.nexwallet.transfer.repository.TransferRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PixDevolutionService {

    private final PixDevolutionRepository pixDevolutionRepository;
    private final TransferRepository transferRepository;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;
    private final FindAccountService findAccountService;

    @Transactional
    public PixDevolution request(CreatePixDevolutionDTO dto) {
        Transfer transfer = transferRepository.lockById(dto.originalTransferId())
                .orElseThrow(() -> new IllegalArgumentException("Original transfer not found"));

        // All devolutions of a transfer together, not each one, stay within its amount.
        BigDecimal committed = pixDevolutionRepository.committedAmount(transfer.getId());
        if (committed.add(dto.amount()).compareTo(transfer.getAmount()) > 0) {
            throw new IllegalArgumentException("Devolution amount exceeds what is left of the original transfer (R$ %s)"
                    .formatted(transfer.getAmount().subtract(committed).max(BigDecimal.ZERO)));
        }

        PixDevolution devolution = new PixDevolution();
        devolution.setOriginalTransferId(dto.originalTransferId());
        devolution.setRequesterAccountId(dto.requesterAccountId());
        devolution.setAmount(dto.amount());
        devolution.setReason(dto.reason());
        devolution.setStatus(PixDevolutionStatus.PENDING);

        return pixDevolutionRepository.save(devolution);
    }

    @Transactional
    public PixDevolution approve(Long devolutionId) {
        // Locked and checked: approving the same devolution twice would return the money twice.
        PixDevolution devolution = pendingDevolution(devolutionId);

        Transfer transfer = transferRepository.lockById(devolution.getOriginalTransferId())
                .orElseThrow(() -> new IllegalArgumentException("Original transfer not found"));

        Account originalSender = transfer.getFromAccount();
        Account originalReceiver = transfer.getToAccount();

        String description = "PIX Devolution for transfer #" + transfer.getId();

        accountFundsService.transferFunds(originalReceiver.getId(), originalSender.getId(), devolution.getAmount());

        createTransactionService.record(new CreateTransactionDTO(originalSender, TransactionTypeEnum.CREDIT, devolution.getAmount(), description));
        createTransactionService.record(new CreateTransactionDTO(originalReceiver, TransactionTypeEnum.DEBIT, devolution.getAmount(), description));

        devolution.setStatus(PixDevolutionStatus.APPROVED);
        devolution.setReviewedAt(LocalDateTime.now());

        return pixDevolutionRepository.save(devolution);
    }

    @Transactional
    public PixDevolution reject(Long devolutionId) {
        PixDevolution devolution = pendingDevolution(devolutionId);

        devolution.setStatus(PixDevolutionStatus.REJECTED);
        devolution.setReviewedAt(LocalDateTime.now());

        return pixDevolutionRepository.save(devolution);
    }

    public List<PixDevolutionResponseDTO> listByAccount(Long accountId, int page, int size) {
        return pixDevolutionRepository.findByRequesterAccountId(accountId, PageRequests.of(page, size, PageRequests.NEWEST_FIRST))
                .stream()
                .map(PixDevolutionResponseDTO::new)
                .toList();
    }

    private PixDevolution pendingDevolution(Long devolutionId) {
        PixDevolution devolution = pixDevolutionRepository.lockById(devolutionId)
                .orElseThrow(() -> new IllegalArgumentException("Devolution not found: " + devolutionId));
        if (devolution.getStatus() != PixDevolutionStatus.PENDING) {
            throw new IllegalArgumentException("Devolution " + devolutionId + " was already " + devolution.getStatus());
        }
        return devolution;
    }
}
