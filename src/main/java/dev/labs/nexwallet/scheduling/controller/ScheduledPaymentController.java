package dev.labs.nexwallet.scheduling.controller;

import dev.labs.nexwallet.common.utils.PageRequests;
import dev.labs.nexwallet.scheduling.dto.CreateScheduledPaymentDTO;
import dev.labs.nexwallet.scheduling.dto.ScheduledPaymentResponseDTO;
import dev.labs.nexwallet.scheduling.service.CreateScheduledPaymentService;
import dev.labs.nexwallet.scheduling.service.FindScheduledPaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/scheduled-payments")
@RequiredArgsConstructor
public class ScheduledPaymentController {

    private final CreateScheduledPaymentService createScheduledPaymentService;
    private final FindScheduledPaymentService findScheduledPaymentService;

    @PostMapping
    public ResponseEntity<ScheduledPaymentResponseDTO> create(@Valid @RequestBody CreateScheduledPaymentDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ScheduledPaymentResponseDTO(createScheduledPaymentService.schedule(dto)));
    }

    @GetMapping("/account/{accountId}")
    public ResponseEntity<List<ScheduledPaymentResponseDTO>> listByAccount(
            @PathVariable Long accountId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = PageRequests.DEFAULT_SIZE_PARAM) int size
    ) {
        return ResponseEntity.ok(findScheduledPaymentService.listByAccount(accountId, page, size));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancel(@PathVariable Long id, @RequestParam Long accountId) {
        findScheduledPaymentService.cancel(id, accountId);
        return ResponseEntity.noContent().build();
    }
}
