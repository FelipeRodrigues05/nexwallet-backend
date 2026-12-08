package dev.labs.nexwallet.domain.http.controller;

import dev.labs.nexwallet.domain.dto.transaction.TransactionResponseDTO;
import dev.labs.nexwallet.domain.service.TransactionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/transaction")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;

    @GetMapping("/account/{id}")
    public ResponseEntity<List<TransactionResponseDTO>> listByAccount(@PathVariable("id") Long accountId) {
        List<TransactionResponseDTO> transactionList = this.transactionService.listByAccount(accountId);

        return ResponseEntity.ok(transactionList);
    }
}
