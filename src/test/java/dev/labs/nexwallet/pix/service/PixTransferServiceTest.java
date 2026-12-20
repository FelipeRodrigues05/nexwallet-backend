package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.pix.dto.PixTransferDTO;
import dev.labs.nexwallet.pix.model.PixKey;
import dev.labs.nexwallet.pix.repository.PixKeyRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import dev.labs.nexwallet.transfer.model.Transfer;
import dev.labs.nexwallet.transfer.repository.TransferRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PixTransferServiceTest {

    @Mock private PixKeyRepository pixKeyRepository;
    @Mock private FindAccountService findAccountService;
    @Mock private AccountFundsService accountFundsService;
    @Mock private CreateTransactionService createTransactionService;
    @Mock private TransferRepository transferRepository;
    @Mock private IncrementPixContactService incrementPixContactService;

    @InjectMocks private PixTransferService pixTransferService;

    @Test
    void movesTheMoneyOnceAndOnlyRecordsTheLegs() {
        Account from = account(1L, "500.00");
        Account to = account(2L, "0.00");
        PixKey key = new PixKey();
        key.setAccount(to);
        key.setKey("bob@mail.com");
        when(findAccountService.getById(1L)).thenReturn(from);
        when(pixKeyRepository.findByKey("bob@mail.com")).thenReturn(Optional.of(key));
        when(transferRepository.save(any(Transfer.class))).thenAnswer(inv -> inv.getArgument(0));

        BigDecimal amount = new BigDecimal("100.00");
        pixTransferService.transfer(new PixTransferDTO(1L, "bob@mail.com", amount, null));

        verify(accountFundsService).transferFunds(1L, 2L, amount);
        ArgumentCaptor<CreateTransactionDTO> legs = ArgumentCaptor.forClass(CreateTransactionDTO.class);
        verify(createTransactionService, times(2)).record(legs.capture());
        assertThat(legs.getAllValues()).extracting(CreateTransactionDTO::type)
                .containsExactly(TransactionTypeEnum.DEBIT, TransactionTypeEnum.CREDIT);
        // create() queues the movement to the transaction-worker, which would apply it a second time.
        verify(createTransactionService, never()).create(any());
    }

    private static Account account(Long id, String balance) {
        Account account = new Account();
        account.setId(id);
        account.setType(AccountTypeEnum.CHECKING);
        account.setStatus(AccountStatusEnum.ACTIVE);
        account.setBalance(new BigDecimal(balance));
        return account;
    }
}
