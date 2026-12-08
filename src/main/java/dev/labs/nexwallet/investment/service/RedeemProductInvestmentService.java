package dev.labs.nexwallet.investment.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.investment.dto.RedeemProductDTO;
import dev.labs.nexwallet.investment.model.InvestmentPosition;
import dev.labs.nexwallet.investment.model.InvestmentProduct;
import dev.labs.nexwallet.investment.repository.InvestmentPositionRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class RedeemProductInvestmentService {

    private final InvestmentPositionRepository investmentPositionRepository;
    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;
    private final InvestmentProductCatalogService investmentProductCatalogService;

    public InvestmentPosition redeem(RedeemProductDTO dto) {
        InvestmentPosition position = investmentPositionRepository
                .findByIdAndAccountId(dto.positionId(), dto.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Position not found"));

        if (!position.isActive()) {
            throw new IllegalArgumentException("Position already redeemed");
        }

        InvestmentProduct product = position.getProduct();
        int minimumDays = product.getMinimumDaysToRedeem();
        LocalDateTime earliestRedeemDate = position.getAppliedAt().plusDays(minimumDays);

        if (earliestRedeemDate.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Cannot redeem before " + minimumDays + " days");
        }

        Account account = findAccountService.getById(dto.accountId());
        accountFundsService.addFunds(dto.accountId(), position.getCurrentAmount());

        createTransactionService.create(new CreateTransactionDTO(
                account,
                TransactionTypeEnum.CREDIT,
                position.getCurrentAmount(),
                "REDEEMED FROM " + product.getName()
        ));

        position.setActive(false);
        position.setRedeemedAt(LocalDateTime.now());

        investmentPositionRepository.save(position);
        // Return the instance loaded with its product: the copy returned by merge would
        // hold a lazy product proxy that the controller cannot read after the call.
        return position;
    }
}
