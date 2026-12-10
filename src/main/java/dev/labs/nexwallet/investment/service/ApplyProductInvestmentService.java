package dev.labs.nexwallet.investment.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.investment.dto.ApplyProductInvestmentDTO;
import dev.labs.nexwallet.investment.model.InvestmentPosition;
import dev.labs.nexwallet.investment.model.InvestmentProduct;
import dev.labs.nexwallet.investment.repository.InvestmentPositionRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ApplyProductInvestmentService {

    private final InvestmentPositionRepository investmentPositionRepository;
    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;
    private final InvestmentProductCatalogService investmentProductCatalogService;

    public InvestmentPosition apply(ApplyProductInvestmentDTO dto) {
        Account account = findAccountService.getById(dto.accountId());
        InvestmentProduct product = investmentProductCatalogService.getById(dto.productId());

        if (dto.amount().compareTo(product.getMinimumAmount()) < 0) {
            throw new IllegalArgumentException("Minimum investment is R$ " + product.getMinimumAmount());
        }

        accountFundsService.subtractFunds(dto.accountId(), dto.amount());

        createTransactionService.create(new CreateTransactionDTO(
                account,
                TransactionTypeEnum.DEBIT,
                dto.amount(),
                "APPLIED TO " + product.getName()
        ));

        InvestmentPosition position = new InvestmentPosition();
        position.setAccount(account);
        position.setProduct(product);
        position.setInvestedAmount(dto.amount());
        position.setCurrentAmount(dto.amount());
        position.setActive(true);

        return investmentPositionRepository.save(position);
    }
}
