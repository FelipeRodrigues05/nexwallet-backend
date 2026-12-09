package dev.labs.nexwallet.loan.controller;

import dev.labs.nexwallet.loan.dto.ApplyLoanDTO;
import dev.labs.nexwallet.loan.dto.LoanInstallmentResponseDTO;
import dev.labs.nexwallet.loan.dto.LoanResponseDTO;
import dev.labs.nexwallet.loan.dto.PayInstallmentDTO;
import dev.labs.nexwallet.loan.service.ApplyLoanService;
import dev.labs.nexwallet.loan.service.FindLoanService;
import dev.labs.nexwallet.loan.service.PayLoanInstallmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/loan")
@RequiredArgsConstructor
public class LoanController {

    private final ApplyLoanService applyLoanService;
    private final PayLoanInstallmentService payLoanInstallmentService;
    private final FindLoanService findLoanService;

    @PostMapping("/apply")
    public ResponseEntity<LoanResponseDTO> apply(@Valid @RequestBody ApplyLoanDTO body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(new LoanResponseDTO(applyLoanService.apply(body)));
    }

    @PostMapping("/pay-installment")
    public ResponseEntity<LoanInstallmentResponseDTO> payInstallment(@Valid @RequestBody PayInstallmentDTO body) {
        return ResponseEntity.ok(new LoanInstallmentResponseDTO(payLoanInstallmentService.pay(body)));
    }

    @GetMapping("/account/{accountId}")
    public ResponseEntity<List<LoanResponseDTO>> listByAccount(@PathVariable Long accountId) {
        return ResponseEntity.ok(findLoanService.listByAccount(accountId));
    }

    @GetMapping("/{id}/installments")
    public ResponseEntity<List<LoanInstallmentResponseDTO>> getInstallments(@PathVariable Long id) {
        return ResponseEntity.ok(findLoanService.getInstallments(id));
    }
}
