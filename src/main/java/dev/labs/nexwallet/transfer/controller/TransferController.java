package dev.labs.nexwallet.transfer.controller;

import dev.labs.nexwallet.transfer.dto.CreateTransferDTO;
import dev.labs.nexwallet.transfer.dto.TransferResponseDTO;
import dev.labs.nexwallet.transfer.model.Transfer;
import dev.labs.nexwallet.transfer.service.CreateTransferService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/transfer")
@RequiredArgsConstructor
public class TransferController {

    private final CreateTransferService createTransferService;

    @PostMapping("/create")
    public ResponseEntity<TransferResponseDTO> createTransfer(@Valid @RequestBody CreateTransferDTO body) {
        Transfer transfer = createTransferService.create(body);
        return ResponseEntity.status(HttpStatus.CREATED).body(new TransferResponseDTO(transfer));
    }
}
