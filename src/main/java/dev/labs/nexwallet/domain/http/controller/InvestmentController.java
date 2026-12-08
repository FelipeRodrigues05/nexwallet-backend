package dev.labs.nexwallet.domain.http.controller;

import dev.labs.nexwallet.domain.dto.investment.ApplyInvestmentDTO;
import dev.labs.nexwallet.domain.dto.investment.InvestmentResponseDTO;
import dev.labs.nexwallet.domain.dto.investment.RedeemInvestmentDTO;
import dev.labs.nexwallet.domain.model.Account;
import dev.labs.nexwallet.domain.service.InvestmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/investment")
@RequiredArgsConstructor
public class InvestmentController {

    private final InvestmentService investmentService;

    @PostMapping("/apply")
    public ResponseEntity<InvestmentResponseDTO> apply(@Valid @RequestBody ApplyInvestmentDTO data) {
        Account investmentAccount = this.investmentService.apply(data);

        return ResponseEntity.status(HttpStatus.CREATED).body(new InvestmentResponseDTO(investmentAccount));
    }

    @PostMapping("/redeem")
    public ResponseEntity<InvestmentResponseDTO> redeem(@Valid @RequestBody RedeemInvestmentDTO data) {
        Account investmentAccount = this.investmentService.redeem(data);

        return ResponseEntity.ok(new InvestmentResponseDTO(investmentAccount));
    }
}
