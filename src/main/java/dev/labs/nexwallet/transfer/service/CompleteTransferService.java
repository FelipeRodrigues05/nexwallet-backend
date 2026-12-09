package dev.labs.nexwallet.transfer.service;

import dev.labs.nexwallet.common.exception.TransferNotFoundException;
import dev.labs.nexwallet.transfer.enums.TransferStatusEnum;
import dev.labs.nexwallet.transfer.model.Transfer;
import dev.labs.nexwallet.transfer.repository.TransferRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CompleteTransferService {

    private static final Logger log = LoggerFactory.getLogger(CompleteTransferService.class);

    private final TransferRepository transferRepository;

    @Transactional
    public void complete(Long transferId) {
        Transfer transfer = transferRepository.findById(transferId).orElseThrow(() ->
                new TransferNotFoundException(String.format("Transfer with ID %s not found", transferId))
        );

        transfer.setStatus(TransferStatusEnum.COMPLETED);
        transferRepository.save(transfer);
        log.info("Transfer completed: id={}", transferId);
    }
}
