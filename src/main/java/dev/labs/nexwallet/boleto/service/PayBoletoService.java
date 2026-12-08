package dev.labs.nexwallet.boleto.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.boleto.dto.PayBoletoDTO;
import dev.labs.nexwallet.boleto.enums.BoletoStatus;
import dev.labs.nexwallet.boleto.model.Boleto;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PayBoletoService {

    private final BoletoRepository boletoRepository;
    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    public Boleto pay(PayBoletoDTO dto) {
        Boleto boleto = boletoRepository.findByBoletoCode(dto.boletoCode())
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

        accountFundsService.subtractFunds(dto.payerAccountId(), boleto.getAmount());
        accountFundsService.addFunds(boleto.getIssuerAccountId(), boleto.getAmount());

        Account issuerAccount = findAccountService.getById(boleto.getIssuerAccountId());

        createTransactionService.create(new CreateTransactionDTO(
                payerAccount,
                TransactionTypeEnum.DEBIT,
                boleto.getAmount(),
                "BOLETO: " + boleto.getDescription()
        ));

        createTransactionService.create(new CreateTransactionDTO(
                issuerAccount,
                TransactionTypeEnum.CREDIT,
                boleto.getAmount(),
                "BOLETO RECEIVED: " + boleto.getDescription()
        ));

        boleto.setStatus(BoletoStatus.PAID);
        boleto.setPaidAt(LocalDateTime.now());
        boleto.setPaidByAccountId(dto.payerAccountId());

        return boletoRepository.save(boleto);
    }
}
