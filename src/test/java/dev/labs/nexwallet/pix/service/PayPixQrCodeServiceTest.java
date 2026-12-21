package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.pix.enums.PixQrCodeType;
import dev.labs.nexwallet.pix.model.PixKey;
import dev.labs.nexwallet.pix.model.PixQrCode;
import dev.labs.nexwallet.pix.repository.PixQrCodeRepository;
import dev.labs.nexwallet.split.service.SplitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PayPixQrCodeServiceTest {

    @Mock private PixQrCodeRepository pixQrCodeRepository;
    @Mock private FindAccountService findAccountService;
    @Mock private SplitService splitService;
    @Mock private FindPixKeyService findPixKeyService;
    @Mock private PixLimitService pixLimitService;

    @InjectMocks private PayPixQrCodeService service;

    private PixQrCode qrCode;

    @BeforeEach
    void setUp() {
        qrCode = new PixQrCode();
        qrCode.setId("qr-1");
        qrCode.setType(PixQrCodeType.DYNAMIC);
        qrCode.setPixKey("loja@example.com");
        qrCode.setAmount(new BigDecimal("50.00"));
        qrCode.setExpiresAt(LocalDateTime.now().plusMinutes(10));
        when(pixQrCodeRepository.findByIdAndActiveTrue("qr-1")).thenReturn(Optional.of(qrCode));
        Account receiver = new Account();
        receiver.setId(2L);
        PixKey key = new PixKey();
        key.setAccount(receiver);
        when(findPixKeyService.getByKey("loja@example.com")).thenReturn(key);
        Account payer = new Account();
        payer.setId(1L);
        when(findAccountService.getById(1L)).thenReturn(payer);
    }

    @Test
    void aDynamicCodeIsUsedUpBeforeTheMoneyMoves() {
        when(pixQrCodeRepository.consume("qr-1")).thenReturn(1);

        assertThat(service.pay(1L, "qr-1", null)).isEqualByComparingTo("50.00");

        verify(splitService).collect(any(), anyString(), anyString(), any(), any(), any(), anyString(), anyString());
    }

    @Test
    void aDynamicCodeAnotherPaymentUsedIsRefused() {
        // Both payments read it as active; only one deactivates it.
        when(pixQrCodeRepository.consume("qr-1")).thenReturn(0);

        assertThatThrownBy(() -> service.pay(1L, "qr-1", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already used");
        verify(splitService, never()).collect(any(), anyString(), anyString(), any(), any(), any(), anyString(), anyString());
    }

    @Test
    void aStaticCodeIsPaidManyTimes() {
        qrCode.setType(PixQrCodeType.STATIC);

        service.pay(1L, "qr-1", null);

        verify(pixQrCodeRepository, never()).consume(anyString());
    }
}
