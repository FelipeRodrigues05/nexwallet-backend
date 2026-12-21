package dev.labs.nexwallet.split.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.boleto.model.Boleto;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import dev.labs.nexwallet.pix.repository.PixQrCodeRepository;
import dev.labs.nexwallet.split.dto.SplitRefundDTO;
import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.model.SplitRefund;
import dev.labs.nexwallet.split.model.SplitSettlement;
import dev.labs.nexwallet.split.repository.SplitRefundRepository;
import dev.labs.nexwallet.split.repository.SplitSettlementRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SplitRefundServiceTest {

    private static final String REF = "BOLETO-CODE";

    @Mock private SplitSettlementRepository settlementRepository;
    @Mock private SplitRefundRepository refundRepository;
    @Mock private BoletoRepository boletoRepository;
    @Mock private PixQrCodeRepository pixQrCodeRepository;
    @Mock private FindAccountService findAccountService;
    @Mock private AccountFundsService accountFundsService;
    @Mock private CreateTransactionService createTransactionService;

    @InjectMocks private SplitRefundService service;

    private SplitSettlement issuerPart;
    private SplitSettlement partnerPart;

    @BeforeEach
    void setUp() {
        // R$100 paid by account 9: issuer (2) got 70, partner (3) got 30.
        issuerPart = settlement(2L, "70.00", true);
        partnerPart = settlement(3L, "30.00", false);
        when(settlementRepository.lockByPaymentReference(REF)).thenReturn(List.of(issuerPart, partnerPart));
        Boleto boleto = new Boleto();
        boleto.setIssuerAccountId(2L);
        when(boletoRepository.findById(5L)).thenReturn(Optional.of(boleto));
        when(refundRepository.findByPaymentReferenceOrderByIdAsc(REF)).thenReturn(List.of());
        when(refundRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(findAccountService.getById(anyLong())).thenAnswer(inv -> {
            Account a = new Account();
            a.setId(inv.getArgument(0));
            return a;
        });
    }

    private static SplitSettlement settlement(Long account, String amount, boolean primary) {
        SplitSettlement s = new SplitSettlement();
        s.setChargeType(ChargeType.BOLETO);
        s.setChargeId("5");
        s.setPaymentReference(REF);
        s.setPayerAccountId(9L);
        s.setRecipientAccountId(account);
        s.setAmount(new BigDecimal(amount));
        s.setPrimaryRecipient(primary);
        return s;
    }

    private static AccountFundsService.Collected collected(long account, String share, String debited, String covered) {
        return new AccountFundsService.Collected(account, new BigDecimal(share), new BigDecimal(debited), new BigDecimal(covered));
    }

    @Test
    @SuppressWarnings("unchecked")
    void refund_takesEachRecipientsProportionAndRecordsEverything() {
        when(accountFundsService.collectFunds(eq(9L), eq(2L), anyList())).thenReturn(List.of(
                collected(3L, "15.00", "15.00", "0"), collected(2L, "35.00", "35.00", "0")));

        SplitRefund refund = service.refund(new SplitRefundDTO(REF, 2L, new BigDecimal("50.00"), "customer return"));

        ArgumentCaptor<List<AccountFundsService.Share>> shares = ArgumentCaptor.forClass(List.class);
        verify(accountFundsService).collectFunds(eq(9L), eq(2L), shares.capture());
        assertThat(shares.getValue()).containsExactly(
                new AccountFundsService.Share(3L, new BigDecimal("15.00")),
                new AccountFundsService.Share(2L, new BigDecimal("35.00")));

        assertThat(partnerPart.getRefundedAmount()).isEqualByComparingTo("15.00");
        assertThat(issuerPart.getRefundedAmount()).isEqualByComparingTo("35.00");
        assertThat(refund.getLegs()).extracting(l -> l.getRecipientAccountId(), l -> l.isPrimaryRecipient())
                .containsExactly(tuple(3L, false), tuple(2L, true));

        ArgumentCaptor<CreateTransactionDTO> records = ArgumentCaptor.forClass(CreateTransactionDTO.class);
        verify(createTransactionService, times(3)).record(records.capture());
        verify(createTransactionService, never()).create(any());
        assertThat(records.getAllValues()).extracting(r -> r.account().getId(), CreateTransactionDTO::type, CreateTransactionDTO::amount)
                .containsExactly(
                        tuple(9L, TransactionTypeEnum.CREDIT, new BigDecimal("50.00")),
                        tuple(3L, TransactionTypeEnum.DEBIT, new BigDecimal("15.00")),
                        tuple(2L, TransactionTypeEnum.DEBIT, new BigDecimal("35.00")));
    }

    @Test
    void refund_recordsWhatTheIssuerCoveredForARecipientWithoutFunds() {
        when(accountFundsService.collectFunds(eq(9L), eq(2L), anyList())).thenReturn(List.of(
                collected(3L, "30.00", "0", "30.00"), collected(2L, "70.00", "100.00", "0")));

        SplitRefund refund = service.refund(new SplitRefundDTO(REF, 2L, new BigDecimal("100.00"), null));

        assertThat(refund.getLegs()).extracting(l -> l.getRecipientAccountId(), l -> l.getDebitedAmount(), l -> l.getCoveredAmount())
                .containsExactly(tuple(3L, BigDecimal.ZERO.setScale(0), new BigDecimal("30.00")),
                        tuple(2L, new BigDecimal("100.00"), BigDecimal.ZERO.setScale(0)));
        // Nothing left the partner: no debit in its statement.
        verify(createTransactionService, times(2)).record(any());
        assertThat(partnerPart.getRefundedAmount()).isEqualByComparingTo("30.00");
    }

    @Test
    void refund_onlyTheIssuerMayRequestIt() {
        assertThatThrownBy(() -> service.refund(new SplitRefundDTO(REF, 3L, new BigDecimal("10.00"), null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("issuer");
        verify(accountFundsService, never()).collectFunds(anyLong(), anyLong(), anyList());
    }

    @Test
    void refund_cannotExceedWhatIsLeftToRefund() {
        SplitRefund earlier = new SplitRefund();
        earlier.setAmount(new BigDecimal("80.00"));
        when(refundRepository.findByPaymentReferenceOrderByIdAsc(REF)).thenReturn(List.of(earlier));

        assertThatThrownBy(() -> service.refund(new SplitRefundDTO(REF, 2L, new BigDecimal("20.01"), null)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(accountFundsService, never()).collectFunds(anyLong(), anyLong(), anyList());
    }

    @Test
    void refund_ofAnUnknownPaymentIsRefused() {
        when(settlementRepository.lockByPaymentReference("nope")).thenReturn(List.of());
        assertThatThrownBy(() -> service.refund(new SplitRefundDTO("nope", 2L, new BigDecimal("10.00"), null)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
