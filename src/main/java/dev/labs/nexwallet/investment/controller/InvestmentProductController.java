package dev.labs.nexwallet.investment.controller;

import dev.labs.nexwallet.investment.dto.ApplyProductInvestmentDTO;
import dev.labs.nexwallet.investment.dto.InvestmentPositionResponseDTO;
import dev.labs.nexwallet.investment.dto.InvestmentProductResponseDTO;
import dev.labs.nexwallet.investment.dto.RedeemProductDTO;
import dev.labs.nexwallet.investment.service.ApplyProductInvestmentService;
import dev.labs.nexwallet.investment.service.InvestmentProductCatalogService;
import dev.labs.nexwallet.investment.service.RedeemProductInvestmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/investment")
@RequiredArgsConstructor
public class InvestmentProductController {

    private final InvestmentProductCatalogService investmentProductCatalogService;
    private final ApplyProductInvestmentService applyProductInvestmentService;
    private final RedeemProductInvestmentService redeemProductInvestmentService;

    @GetMapping("/products")
    public ResponseEntity<List<InvestmentProductResponseDTO>> listProducts() {
        return ResponseEntity.ok(investmentProductCatalogService.listAll());
    }

    @PostMapping("/products/apply")
    public ResponseEntity<InvestmentPositionResponseDTO> applyToProduct(@Valid @RequestBody ApplyProductInvestmentDTO body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new InvestmentPositionResponseDTO(applyProductInvestmentService.apply(body)));
    }

    @PostMapping("/products/redeem")
    public ResponseEntity<InvestmentPositionResponseDTO> redeemProduct(@Valid @RequestBody RedeemProductDTO body) {
        return ResponseEntity.ok(new InvestmentPositionResponseDTO(redeemProductInvestmentService.redeem(body)));
    }
}
