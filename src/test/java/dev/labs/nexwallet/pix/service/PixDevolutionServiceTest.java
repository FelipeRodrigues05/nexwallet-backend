package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.pix.dto.CreatePixDevolutionDTO;
import dev.labs.nexwallet.pix.enums.PixDevolutionStatus;
import dev.labs.nexwallet.pix.model.PixDevolution;
import dev.labs.nexwallet.pix.repository.PixDevolutionRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import dev.labs.nexwallet.transfer.model.Transfer;
import dev.labs.nexwallet.transfer.repository.TransferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PixDevolutionServiceTest {

    @Mock private PixDevolutionRepository pixDevolutionRepository;
    @Mock private TransferRepository transferRepository;
    @Mock private AccountFundsService accountFundsService;
    @Mock private CreateTransactionService createTransactionService;
    @Mock private FindAccountService findAccountService;

    @InjectMocks private PixDevolutionService service;

    private Transfer transfer;
    private PixDevolution devolution;

    @BeforeEach
    void setUp() {
        Account sender = new Account();
        sender.setId(1L);
        Account receiver = new Account();
        receiver.setId(2L);
        transfer = new Transfer();
        transfer.setId(10L);
        transfer.setFromAccount(sender);
        transfer.setToAccount(receiver);
        transfer.setAmount(new BigDecimal("100.00"));
        when(transferRepository.lockById(10L)).thenReturn(Optional.of(transfer));

        devolution = new PixDevolution();
        devolution.setId(5L);
        devolution.setOriginalTransferId(10L);
        devolution.setAmount(new BigDecimal("40.00"));
        devolution.setStatus(PixDevolutionStatus.PENDING);
        when(pixDevolutionRepository.lockById(5L)).thenReturn(Optional.of(devolution));
        when(pixDevolutionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(pixDevolutionRepository.committedAmount(10L)).thenReturn(BigDecimal.ZERO);
    }

    @Test
    void approve_returnsTheMoneyAndRecordsBothSides() {
        service.approve(5L);

        verify(accountFundsService).transferFunds(2L, 1L, new BigDecimal("40.00"));
        ArgumentCaptor<CreateTransactionDTO> records = ArgumentCaptor.forClass(CreateTransactionDTO.class);
        verify(createTransactionService, times(2)).record(records.capture());
        assertThat(records.getAllValues()).extracting(r -> r.account().getId(), CreateTransactionDTO::type)
                .containsExactlyInAnyOrder(tuple(1L, TransactionTypeEnum.CREDIT), tuple(2L, TransactionTypeEnum.DEBIT));
        assertThat(devolution.getStatus()).isEqualTo(PixDevolutionStatus.APPROVED);
    }

    @Test
    void approve_twiceReturnsTheMoneyOnce() {
        service.approve(5L);

        assertThatThrownBy(() -> service.approve(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already APPROVED");
        verify(accountFundsService, times(1)).transferFunds(anyLong(), anyLong(), any());
    }

    @Test
    void reject_ofAnApprovedDevolutionIsRefused() {
        devolution.setStatus(PixDevolutionStatus.APPROVED);

        assertThatThrownBy(() -> service.reject(5L)).isInstanceOf(IllegalArgumentException.class);
        verify(pixDevolutionRepository, never()).save(any());
    }

    @Test
    void request_countsTheDevolutionsAlreadyRequested() {
        // R$70 of the R$100 already requested or returned: R$40 more would exceed it.
        when(pixDevolutionRepository.committedAmount(10L)).thenReturn(new BigDecimal("70.00"));

        assertThatThrownBy(() -> service.request(new CreatePixDevolutionDTO(10L, 2L, new BigDecimal("40.00"), "duplicate")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("30.00");
        verify(pixDevolutionRepository, never()).save(any());
    }

    @Test
    void request_withinWhatIsLeftIsAccepted() {
        when(pixDevolutionRepository.committedAmount(10L)).thenReturn(new BigDecimal("60.00"));

        PixDevolution created = service.request(new CreatePixDevolutionDTO(10L, 2L, new BigDecimal("40.00"), "rest"));

        assertThat(created.getStatus()).isEqualTo(PixDevolutionStatus.PENDING);
    }
}
