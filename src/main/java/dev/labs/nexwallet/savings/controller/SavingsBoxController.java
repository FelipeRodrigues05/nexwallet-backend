package dev.labs.nexwallet.savings.controller;

import dev.labs.nexwallet.savings.dto.CreateSavingsBoxDTO;
import dev.labs.nexwallet.savings.dto.SavingsBoxDepositDTO;
import dev.labs.nexwallet.savings.dto.SavingsBoxResponseDTO;
import dev.labs.nexwallet.savings.dto.SavingsBoxWithdrawDTO;
import dev.labs.nexwallet.savings.model.SavingsBox;
import dev.labs.nexwallet.savings.service.CreateSavingsBoxService;
import dev.labs.nexwallet.savings.service.FindSavingsBoxService;
import dev.labs.nexwallet.savings.service.SavingsBoxDepositService;
import dev.labs.nexwallet.savings.service.SavingsBoxWithdrawService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/savings-box")
@RequiredArgsConstructor
public class SavingsBoxController {

    private final CreateSavingsBoxService createSavingsBoxService;
    private final SavingsBoxDepositService savingsBoxDepositService;
    private final SavingsBoxWithdrawService savingsBoxWithdrawService;
    private final FindSavingsBoxService findSavingsBoxService;

    @PostMapping
    public ResponseEntity<SavingsBoxResponseDTO> create(@Valid @RequestBody CreateSavingsBoxDTO body) {
        SavingsBox box = createSavingsBoxService.create(body);
        return ResponseEntity.status(HttpStatus.CREATED).body(new SavingsBoxResponseDTO(box));
    }

    @PostMapping("/{id}/deposit")
    public ResponseEntity<SavingsBoxResponseDTO> deposit(
            @PathVariable Long id,
            @Valid @RequestBody SavingsBoxDepositDTO body) {
        return ResponseEntity.ok(new SavingsBoxResponseDTO(savingsBoxDepositService.deposit(id, body)));
    }

    @PostMapping("/{id}/withdraw")
    public ResponseEntity<SavingsBoxResponseDTO> withdraw(
            @PathVariable Long id,
            @Valid @RequestBody SavingsBoxWithdrawDTO body) {
        return ResponseEntity.ok(new SavingsBoxResponseDTO(savingsBoxWithdrawService.withdraw(id, body)));
    }

    @GetMapping("/account/{accountId}")
    public ResponseEntity<List<SavingsBoxResponseDTO>> listByAccount(@PathVariable Long accountId) {
        List<SavingsBoxResponseDTO> response = findSavingsBoxService.listByAccount(accountId)
                .stream()
                .map(SavingsBoxResponseDTO::new)
                .toList();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<SavingsBoxResponseDTO> getById(@PathVariable Long id) {
        return ResponseEntity.ok(new SavingsBoxResponseDTO(findSavingsBoxService.getById(id)));
    }
}
