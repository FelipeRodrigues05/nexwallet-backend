package dev.labs.nexwallet.boleto.controller;

import dev.labs.nexwallet.boleto.dto.BoletoResponseDTO;
import dev.labs.nexwallet.boleto.dto.EmitBoletoDTO;
import dev.labs.nexwallet.boleto.dto.PayBoletoDTO;
import dev.labs.nexwallet.boleto.service.EmitBoletoService;
import dev.labs.nexwallet.boleto.service.FindBoletoService;
import dev.labs.nexwallet.payment.idempotency.PaymentRequestExecutor;
import dev.labs.nexwallet.payment.operation.BoletoPaymentOperation;
import dev.labs.nexwallet.common.utils.PageRequests;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/boleto")
@RequiredArgsConstructor
public class BoletoController {

    private final EmitBoletoService emitBoletoService;
    private final PaymentRequestExecutor paymentRequestExecutor;
    private final FindBoletoService findBoletoService;

    @PostMapping("/emit")
    public ResponseEntity<BoletoResponseDTO> emit(@Valid @RequestBody EmitBoletoDTO body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(new BoletoResponseDTO(emitBoletoService.emit(body)));
    }

    @PostMapping("/pay")
    public ResponseEntity<Object> pay(
            @RequestHeader(value = PaymentRequestExecutor.HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody PayBoletoDTO body) {
        return paymentRequestExecutor.execute(BoletoPaymentOperation.NAME, idempotencyKey, body);
    }

    @GetMapping("/{code}")
    public ResponseEntity<BoletoResponseDTO> getByCode(@PathVariable String code) {
        return ResponseEntity.ok(new BoletoResponseDTO(findBoletoService.getByCode(code)));
    }

    @GetMapping("/account/{accountId}")
    public ResponseEntity<List<BoletoResponseDTO>> listByAccount(
            @PathVariable Long accountId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE_PARAM) int size
    ) {
        return ResponseEntity.ok(
                findBoletoService.listByIssuer(accountId, page, size).stream().map(BoletoResponseDTO::new).toList()
        );
    }
}
