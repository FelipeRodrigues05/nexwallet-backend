package dev.labs.nexwallet.pix.controller;

import dev.labs.nexwallet.pix.dto.CreatePixQrCodeDTO;
import dev.labs.nexwallet.pix.dto.DictQueryResponseDTO;
import dev.labs.nexwallet.pix.dto.PixQrCodeResponseDTO;
import dev.labs.nexwallet.pix.service.DictService;
import dev.labs.nexwallet.pix.service.GeneratePixQrCodeService;
import dev.labs.nexwallet.payment.idempotency.PaymentRequestExecutor;
import dev.labs.nexwallet.payment.operation.PixQrCodePaymentOperation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/pix")
@RequiredArgsConstructor
public class PixQrCodeController {

    private final GeneratePixQrCodeService generatePixQrCodeService;
    private final PaymentRequestExecutor paymentRequestExecutor;
    private final DictService dictService;

    @PostMapping("/qrcode")
    public ResponseEntity<PixQrCodeResponseDTO> generate(@Valid @RequestBody CreatePixQrCodeDTO body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new PixQrCodeResponseDTO(generatePixQrCodeService.generate(body)));
    }

    @DeleteMapping("/qrcode/{id}")
    public ResponseEntity<Void> deactivate(@PathVariable String id, @RequestParam Long accountId) {
        generatePixQrCodeService.deactivate(id, accountId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/qrcode/{id}/pay")
    public ResponseEntity<Object> pay(
            @RequestHeader(value = PaymentRequestExecutor.HEADER, required = false) String idempotencyKey,
            @PathVariable String id,
            @RequestParam Long payerAccountId,
            @RequestParam(required = false) BigDecimal amount) {
        return paymentRequestExecutor.execute(PixQrCodePaymentOperation.NAME, idempotencyKey,
                new PixQrCodePaymentOperation.Request(id, payerAccountId, amount));
    }

    @GetMapping("/dict/{key}")
    public ResponseEntity<DictQueryResponseDTO> queryDict(@PathVariable String key) {
        return ResponseEntity.ok(dictService.query(key));
    }
}
