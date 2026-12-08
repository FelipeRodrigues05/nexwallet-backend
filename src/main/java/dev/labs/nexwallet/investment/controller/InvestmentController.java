package dev.labs.nexwallet.investment.controller;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.investment.dto.ApplyInvestmentDTO;
import dev.labs.nexwallet.investment.dto.InvestmentResponseDTO;
import dev.labs.nexwallet.investment.dto.RedeemInvestmentDTO;
import dev.labs.nexwallet.investment.service.ApplyInvestmentService;
import dev.labs.nexwallet.investment.service.RedeemInvestmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/investment")
@RequiredArgsConstructor
public class InvestmentController {

    private final ApplyInvestmentService applyInvestmentService;
    private final RedeemInvestmentService redeemInvestmentService;

    @PostMapping("/apply")
    public ResponseEntity<InvestmentResponseDTO> apply(@Valid @RequestBody ApplyInvestmentDTO data) {
        Account account = applyInvestmentService.apply(data);
        return ResponseEntity.status(HttpStatus.CREATED).body(new InvestmentResponseDTO(account));
    }

    @PostMapping("/redeem")
    public ResponseEntity<InvestmentResponseDTO> redeem(@Valid @RequestBody RedeemInvestmentDTO data) {
        Account account = redeemInvestmentService.redeem(data);
        return ResponseEntity.ok(new InvestmentResponseDTO(account));
    }
}
