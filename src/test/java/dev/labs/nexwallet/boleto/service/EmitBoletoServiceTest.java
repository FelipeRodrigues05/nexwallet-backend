package dev.labs.nexwallet.boleto.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.boleto.dto.EmitBoletoDTO;
import dev.labs.nexwallet.boleto.enums.BoletoStatus;
import dev.labs.nexwallet.boleto.model.Boleto;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import dev.labs.nexwallet.boleto.utils.BoletoCodeGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmitBoletoServiceTest {

    @Mock private BoletoRepository boletoRepository;
    @Mock private FindAccountService findAccountService;
    @Mock private BoletoCodeGenerator boletoCodeGenerator;
    @Mock private dev.labs.nexwallet.split.service.SplitService splitService;

    @InjectMocks private EmitBoletoService emitBoletoService;

    private Account account;

    @BeforeEach
    void setUp() {
        account = new Account();
        account.setId(1L);
        account.setStatus(AccountStatusEnum.ACTIVE);
    }

    @Test
    void emit_shouldSaveBoletoWithGeneratedCode() {
        String generatedCode = "34191.75000 00000.000000 00000.000000 0 10000000000100";
        EmitBoletoDTO dto = new EmitBoletoDTO(1L, "123.456.789-00", new BigDecimal("100.00"), "Test boleto", LocalDate.now().plusDays(5));

        when(findAccountService.getById(1L)).thenReturn(account);
        when(boletoCodeGenerator.generate(any(), any())).thenReturn(generatedCode);
        when(boletoRepository.save(any())).thenAnswer(invocation -> {
            Boleto saved = invocation.getArgument(0);
            saved.setId(42L);
            return saved;
        });

        Boleto result = emitBoletoService.emit(dto);

        assertThat(result.getStatus()).isEqualTo(BoletoStatus.PENDING);
        assertThat(result.getBoletoCode()).isEqualTo(generatedCode);
        org.mockito.Mockito.verify(splitService).saveRules(dev.labs.nexwallet.split.enums.ChargeType.BOLETO, "42", 1L,
                new BigDecimal("100.00"), null);
    }

    @Test
    void emit_shouldThrowWhenAccountNotActive() {
        account.setStatus(AccountStatusEnum.BLOCKED);
        EmitBoletoDTO dto = new EmitBoletoDTO(1L, "123.456.789-00", new BigDecimal("100.00"), "Test boleto", LocalDate.now().plusDays(5));

        when(findAccountService.getById(1L)).thenReturn(account);

        assertThatThrownBy(() -> emitBoletoService.emit(dto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not active");
    }
}
