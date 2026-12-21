package dev.labs.nexwallet.transaction.controller;

import dev.labs.nexwallet.common.utils.PageRequests;
import dev.labs.nexwallet.transaction.dto.TransactionResponseDTO;
import dev.labs.nexwallet.transaction.service.FindTransactionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/transaction")
@RequiredArgsConstructor
public class TransactionController {

    private final FindTransactionService findTransactionService;

    // Named accountId: OwnershipGuard checks it against the caller.
    @GetMapping("/account/{accountId}")
    public ResponseEntity<List<TransactionResponseDTO>> listByAccount(
            @PathVariable Long accountId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE_PARAM) int size
    ) {
        return ResponseEntity.ok(findTransactionService.listByAccount(accountId, page, size));
    }
}
