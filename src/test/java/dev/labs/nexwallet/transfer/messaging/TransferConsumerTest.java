package dev.labs.nexwallet.transfer.messaging;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.screening.ComplianceScreeningClient.ScreeningDecision;
import dev.labs.nexwallet.account.screening.PreApprovalContext;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.common.exception.ComplianceUnavailableException;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.common.exception.MovementRejectedException;
import dev.labs.nexwallet.common.exception.MovementUnderReviewException;
import dev.labs.nexwallet.common.messaging.EventEnvelope;
import dev.labs.nexwallet.common.messaging.EventTypes;
import dev.labs.nexwallet.common.messaging.IdempotentConsumer;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import dev.labs.nexwallet.transfer.enums.TransferStatusEnum;
import dev.labs.nexwallet.transfer.model.Transfer;
import dev.labs.nexwallet.transfer.repository.TransferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferConsumerTest {

    private static final BigDecimal AMOUNT = new BigDecimal("150.00");
    private static final ScreeningDecision DECISION = new ScreeningDecision(UUID.randomUUID(), 60, "REVIEW", List.of());

    @Mock private TransferRepository transferRepository;
    @Mock private AccountFundsService accountFundsService;
    @Mock private CreateTransactionService createTransactionService;
    @Mock private TransferPublisher transferPublisher;
    @Mock private IdempotentConsumer idempotentConsumer;
    @Mock private NexWalletMetrics metrics;

    @InjectMocks private TransferConsumer consumer;

    private Transfer transfer;

    @BeforeEach
    void setUp() {
        Account from = new Account();
        from.setId(1L);
        Account to = new Account();
        to.setId(2L);

        transfer = new Transfer();
        transfer.setId(10L);
        transfer.setFromAccount(from);
        transfer.setToAccount(to);
        transfer.setAmount(AMOUNT);
        transfer.setDescription("rent");
        transfer.setStatus(TransferStatusEnum.PENDING);

        doAnswer(inv -> {
            inv.<Runnable>getArgument(3).run();
            return null;
        }).when(idempotentConsumer).handle(eq(TransferConsumer.CONSUMER), any(EventEnvelope.class),
                eq(EventTypes.TRANSFER_REQUESTED), any(Runnable.class));
        when(transferRepository.findById(10L)).thenReturn(Optional.of(transfer));
    }

    @Test
    void movesBothLegsAtomicallyAndRecordsThemWithoutQueueing() {
        consumer.consume(event());

        verify(accountFundsService).transferFunds(1L, 2L, AMOUNT);
        ArgumentCaptor<CreateTransactionDTO> legs = ArgumentCaptor.forClass(CreateTransactionDTO.class);
        verify(createTransactionService, times(2)).record(legs.capture());
        assertThat(legs.getAllValues()).extracting(CreateTransactionDTO::type)
                .containsExactly(TransactionTypeEnum.DEBIT, TransactionTypeEnum.CREDIT);
        verify(createTransactionService, never()).create(any());
        verify(transferPublisher).publishResponse(10L);
        verify(metrics).transferProcessed("completed");
    }

    @Test
    void heldForReviewParksTheTransferWithItsCaseAndMovesNothing() {
        doThrow(new MovementUnderReviewException(DECISION))
                .when(accountFundsService).transferFunds(anyLong(), anyLong(), any(BigDecimal.class));

        consumer.consume(event());

        assertThat(transfer.getStatus()).isEqualTo(TransferStatusEnum.HELD_FOR_REVIEW);
        assertThat(transfer.getScreeningId()).isEqualTo(DECISION.screeningId());
        verify(transferRepository).save(transfer);
        verifyNoInteractions(createTransactionService);
        verify(transferPublisher, never()).publishResponse(anyLong());
        verify(metrics).transferProcessed("held");
    }

    @Test
    void aReleasedTransferPresentsItsCaseAsPreApproval() {
        UUID caseId = UUID.randomUUID();
        transfer.setScreeningId(caseId);
        AtomicReference<UUID> seen = new AtomicReference<>();
        doAnswer(inv -> {
            seen.set(PreApprovalContext.current());
            return null;
        }).when(accountFundsService).transferFunds(anyLong(), anyLong(), any(BigDecimal.class));

        consumer.consume(event());

        assertThat(seen.get()).isEqualTo(caseId);
        assertThat(PreApprovalContext.current()).isNull();
        verify(transferPublisher).publishResponse(10L);
    }

    @Test
    void rejectedFailsTheTransfer() {
        doThrow(new MovementRejectedException(DECISION))
                .when(accountFundsService).transferFunds(anyLong(), anyLong(), any(BigDecimal.class));

        consumer.consume(event());

        assertThat(transfer.getStatus()).isEqualTo(TransferStatusEnum.FAILED);
        verifyNoInteractions(createTransactionService);
    }

    @Test
    void insufficientFundsAtExecutionFailsTheTransfer() {
        doThrow(new InsufficientFundsException("Insufficient funds in account"))
                .when(accountFundsService).transferFunds(anyLong(), anyLong(), any(BigDecimal.class));

        consumer.consume(event());

        assertThat(transfer.getStatus()).isEqualTo(TransferStatusEnum.FAILED);
        verifyNoInteractions(createTransactionService);
        verify(transferPublisher, never()).publishResponse(anyLong());
        verify(metrics).transferProcessed("insufficient_funds");
    }

    @Test
    void complianceUnavailableIsRethrownForRetry() {
        doThrow(new ComplianceUnavailableException("timed out", null))
                .when(accountFundsService).transferFunds(anyLong(), anyLong(), any(BigDecimal.class));

        assertThatThrownBy(() -> consumer.consume(event())).isInstanceOf(ComplianceUnavailableException.class);
        assertThat(transfer.getStatus()).isEqualTo(TransferStatusEnum.PENDING);
        verifyNoInteractions(createTransactionService);
    }

    @Test
    void transferNoLongerPendingIsSkipped() {
        transfer.setStatus(TransferStatusEnum.COMPLETED);

        consumer.consume(event());

        verifyNoInteractions(accountFundsService, createTransactionService, transferPublisher);
    }

    private static EventEnvelope event() {
        return new EventEnvelope(UUID.randomUUID(), EventTypes.TRANSFER_REQUESTED, EventTypes.CURRENT_VERSION,
                Instant.now(), "corr", null, JsonNodeFactory.instance.objectNode().put("transferId", 10L));
    }
}
