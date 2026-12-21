package dev.labs.nexwallet.boleto.service;

import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.service.SplitService;
import org.springframework.transaction.annotation.Transactional;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.boleto.dto.PayBoletoDTO;
import dev.labs.nexwallet.boleto.enums.BoletoStatus;
import dev.labs.nexwallet.boleto.model.Boleto;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PayBoletoService {

    private final BoletoRepository boletoRepository;
    private final FindAccountService findAccountService;
    private final SplitService splitService;

    @Transactional
    public Boleto pay(PayBoletoDTO dto) {
        Boleto boleto = boletoRepository.lockByBoletoCode(dto.boletoCode())
                .orElseThrow(() -> new IllegalArgumentException("Boleto not found"));

        if (boleto.getStatus() != BoletoStatus.PENDING) {
            throw new IllegalArgumentException("Boleto is not payable (status: " + boleto.getStatus() + ")");
        }

        if (boleto.getDueDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Boleto has expired");
        }

        Account payerAccount = findAccountService.getById(dto.payerAccountId());

        if (payerAccount.getBalance().compareTo(boleto.getAmount()) < 0) {
            throw new InsufficientFundsException("Insufficient funds to pay boleto");
        }

        Account issuerAccount = findAccountService.getById(boleto.getIssuerAccountId());
        splitService.collect(ChargeType.BOLETO, boleto.getId().toString(), boleto.getBoletoCode(),
                payerAccount, issuerAccount, boleto.getAmount(),
                "BOLETO: " + boleto.getDescription(), "BOLETO RECEIVED: " + boleto.getDescription());

        boleto.setStatus(BoletoStatus.PAID);
        boleto.setPaidAt(LocalDateTime.now());
        boleto.setPaidByAccountId(dto.payerAccountId());

        return boletoRepository.save(boleto);
    }
}
