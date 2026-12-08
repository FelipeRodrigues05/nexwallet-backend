package dev.labs.nexwallet.boleto.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.boleto.dto.EmitBoletoDTO;
import dev.labs.nexwallet.boleto.enums.BoletoStatus;
import dev.labs.nexwallet.boleto.model.Boleto;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import dev.labs.nexwallet.boleto.utils.BoletoCodeGenerator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EmitBoletoService {

    private final BoletoRepository boletoRepository;
    private final FindAccountService findAccountService;
    private final BoletoCodeGenerator boletoCodeGenerator;

    public Boleto emit(EmitBoletoDTO dto) {
        Account issuerAccount = findAccountService.getById(dto.issuerAccountId());

        if (issuerAccount.getStatus() != AccountStatusEnum.ACTIVE) {
            throw new IllegalArgumentException("Issuer account is not active");
        }

        String generatedCode = boletoCodeGenerator.generate(dto.amount(), dto.dueDate());

        Boleto boleto = new Boleto();
        boleto.setIssuerAccountId(dto.issuerAccountId());
        boleto.setPayerDocument(dto.payerDocument());
        boleto.setAmount(dto.amount());
        boleto.setDescription(dto.description());
        boleto.setBoletoCode(generatedCode);
        boleto.setStatus(BoletoStatus.PENDING);
        boleto.setDueDate(dto.dueDate());

        return boletoRepository.save(boleto);
    }
}
