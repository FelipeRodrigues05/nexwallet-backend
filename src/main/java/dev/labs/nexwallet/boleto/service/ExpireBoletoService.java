package dev.labs.nexwallet.boleto.service;

import dev.labs.nexwallet.boleto.enums.BoletoStatus;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class ExpireBoletoService {

    private static final Logger log = LoggerFactory.getLogger(ExpireBoletoService.class);

    private final BoletoRepository boletoRepository;

    /** Expires every overdue pending boleto with one UPDATE instead of loading them. */
    @Transactional
    public int expireOverdue() {
        int expired = boletoRepository.updateStatusWhereDueDateBefore(
                BoletoStatus.PENDING, BoletoStatus.EXPIRED, LocalDate.now(), LocalDateTime.now()
        );
        log.info("Expired {} overdue boletos", expired);
        return expired;
    }
}
