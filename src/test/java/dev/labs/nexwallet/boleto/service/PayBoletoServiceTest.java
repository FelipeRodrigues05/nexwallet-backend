package dev.labs.nexwallet.boleto.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.boleto.dto.PayBoletoDTO;
import dev.labs.nexwallet.boleto.enums.BoletoStatus;
import dev.labs.nexwallet.boleto.model.Boleto;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.service.SplitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayBoletoServiceTest {

    @Mock private BoletoRepository boletoRepository;
    @Mock private FindAccountService findAccountService;
    @Mock private SplitService splitService;

    @InjectMocks private PayBoletoService payBoletoService;

    private Boleto boleto;
    private Account payerAccount;
    private Account issuerAccount;

    @BeforeEach
    void setUp() {
        boleto = new Boleto();
        boleto.setId(9L);
        boleto.setBoletoCode("TEST-CODE");
        boleto.setIssuerAccountId(2L);
        boleto.setAmount(new BigDecimal("500.00"));
        boleto.setStatus(BoletoStatus.PENDING);
        boleto.setDueDate(LocalDate.now().plusDays(5));

        payerAccount = new Account();
        payerAccount.setId(1L);
        payerAccount.setBalance(new BigDecimal("1000.00"));

        issuerAccount = new Account();
        issuerAccount.setId(2L);
    }

    @Test
    void pay_shouldCollectThroughTheSplitServiceAndMarkPaid() {
        PayBoletoDTO dto = new PayBoletoDTO(1L, "TEST-CODE");

        when(boletoRepository.lockByBoletoCode("TEST-CODE")).thenReturn(Optional.of(boleto));
        when(findAccountService.getById(1L)).thenReturn(payerAccount);
        when(findAccountService.getById(2L)).thenReturn(issuerAccount);
        when(boletoRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Boleto result = payBoletoService.pay(dto);

        assertThat(result.getStatus()).isEqualTo(BoletoStatus.PAID);
        verify(splitService).collect(eq(ChargeType.BOLETO), eq("9"), eq("TEST-CODE"), eq(payerAccount),
                eq(issuerAccount), eq(new BigDecimal("500.00")), anyString(), anyString());
    }

    @Test
    void pay_shouldThrowWhenAlreadyPaid() {
        boleto.setStatus(BoletoStatus.PAID);
        PayBoletoDTO dto = new PayBoletoDTO(1L, "TEST-CODE");

        when(boletoRepository.lockByBoletoCode("TEST-CODE")).thenReturn(Optional.of(boleto));

        assertThatThrownBy(() -> payBoletoService.pay(dto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not payable");
    }

    @Test
    void pay_shouldThrowWhenExpired() {
        boleto.setDueDate(LocalDate.now().minusDays(1));
        PayBoletoDTO dto = new PayBoletoDTO(1L, "TEST-CODE");

        when(boletoRepository.lockByBoletoCode("TEST-CODE")).thenReturn(Optional.of(boleto));

        assertThatThrownBy(() -> payBoletoService.pay(dto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void pay_shouldThrowWhenInsufficientFunds() {
        payerAccount.setBalance(new BigDecimal("100.00"));
        boleto.setAmount(new BigDecimal("500.00"));
        PayBoletoDTO dto = new PayBoletoDTO(1L, "TEST-CODE");

        when(boletoRepository.lockByBoletoCode("TEST-CODE")).thenReturn(Optional.of(boleto));
        when(findAccountService.getById(1L)).thenReturn(payerAccount);

        assertThatThrownBy(() -> payBoletoService.pay(dto))
                .isInstanceOf(InsufficientFundsException.class);
    }
}
