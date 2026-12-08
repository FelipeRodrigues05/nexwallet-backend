package dev.labs.nexwallet.pix.service;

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

    public PixDevolution request(CreatePixDevolutionDTO dto) {
        Transfer transfer = transferRepository.findById(dto.originalTransferId())
                .orElseThrow(() -> new IllegalArgumentException("Original transfer not found"));

        if (dto.amount().compareTo(transfer.getAmount()) > 0) {
            throw new IllegalArgumentException("Devolution amount exceeds original transfer");
        }

        PixDevolution devolution = new PixDevolution();
        devolution.setOriginalTransferId(dto.originalTransferId());
        devolution.setRequesterAccountId(dto.requesterAccountId());
        devolution.setAmount(dto.amount());
        devolution.setReason(dto.reason());
        devolution.setStatus(PixDevolutionStatus.PENDING);

        return pixDevolutionRepository.save(devolution);
    }

    public PixDevolution approve(Long devolutionId) {
        PixDevolution devolution = pixDevolutionRepository.findById(devolutionId)
                .orElseThrow(() -> new IllegalArgumentException("Devolution not found: " + devolutionId));

        Transfer transfer = transferRepository.findById(devolution.getOriginalTransferId())
                .orElseThrow(() -> new IllegalArgumentException("Original transfer not found"));

        Account originalSender = transfer.getFromAccount();
        Account originalReceiver = transfer.getToAccount();

        String description = "PIX Devolution for transfer #" + transfer.getId();

        accountFundsService.subtractFunds(originalReceiver.getId(), devolution.getAmount());
        accountFundsService.addFunds(originalSender.getId(), devolution.getAmount());

        createTransactionService.create(new CreateTransactionDTO(originalSender, TransactionTypeEnum.CREDIT, devolution.getAmount(), description));

        devolution.setStatus(PixDevolutionStatus.APPROVED);
        devolution.setReviewedAt(LocalDateTime.now());

        return pixDevolutionRepository.save(devolution);
    }

    public PixDevolution reject(Long devolutionId) {
        PixDevolution devolution = pixDevolutionRepository.findById(devolutionId)
                .orElseThrow(() -> new IllegalArgumentException("Devolution not found: " + devolutionId));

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
}
