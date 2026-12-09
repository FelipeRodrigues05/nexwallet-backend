package dev.labs.nexwallet.card.controller;

import dev.labs.nexwallet.card.dto.CardResponseDTO;
import dev.labs.nexwallet.card.dto.CreateVirtualCardDTO;
import dev.labs.nexwallet.card.dto.InstallmentPlanResponseDTO;
import dev.labs.nexwallet.card.dto.InstallmentPurchaseDTO;
import dev.labs.nexwallet.card.dto.LimitIncreaseResponseDTO;
import dev.labs.nexwallet.card.dto.RequestLimitIncreaseDTO;
import dev.labs.nexwallet.card.dto.VirtualCardResponseDTO;
import dev.labs.nexwallet.card.model.Card;
import dev.labs.nexwallet.card.model.LimitIncreaseRequest;
import dev.labs.nexwallet.card.model.VirtualCard;
import dev.labs.nexwallet.card.repository.VirtualCardRepository;
import dev.labs.nexwallet.card.service.CreateCardService;
import dev.labs.nexwallet.card.service.FindCardByIdService;
import dev.labs.nexwallet.card.service.InstallmentService;
import dev.labs.nexwallet.card.service.LimitIncreaseService;
import dev.labs.nexwallet.card.service.VirtualCardService;
import dev.labs.nexwallet.common.exception.CardNotFoundException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/card")
@RequiredArgsConstructor
public class CardManagementController {

    private final CreateCardService createCardService;
    private final FindCardByIdService findCardByIdService;
    private final VirtualCardService virtualCardService;
    private final VirtualCardRepository virtualCardRepository;
    private final InstallmentService installmentService;
    private final LimitIncreaseService limitIncreaseService;

    @PostMapping("/{cardId}/block")
    public ResponseEntity<CardResponseDTO> block(@PathVariable String cardId) {
        Card card = findCardByIdService.getById(cardId);
        Card blocked = createCardService.block(card);
        return ResponseEntity.ok(new CardResponseDTO(blocked));
    }

    @PostMapping("/{cardId}/unblock")
    public ResponseEntity<CardResponseDTO> unblock(@PathVariable String cardId) {
        Card card = findCardByIdService.getById(cardId);
        Card unblocked = createCardService.unblock(card);
        return ResponseEntity.ok(new CardResponseDTO(unblocked));
    }

    @PostMapping("/virtual")
    public ResponseEntity<CardResponseDTO> createVirtual(@Valid @RequestBody CreateVirtualCardDTO body) {
        Card card = virtualCardService.createVirtual(body.accountId());
        return ResponseEntity.status(HttpStatus.CREATED).body(new CardResponseDTO(card));
    }

    @GetMapping("/{cardId}/virtual")
    public ResponseEntity<VirtualCardResponseDTO> getVirtualCard(@PathVariable String cardId) {
        VirtualCard virtualCard = virtualCardRepository.findByCardId(cardId).orElseThrow(() ->
                new CardNotFoundException("Virtual card not found for card " + cardId));
        return ResponseEntity.ok(new VirtualCardResponseDTO(virtualCard));
    }

    @PostMapping("/installment")
    public ResponseEntity<InstallmentPlanResponseDTO> createInstallment(@Valid @RequestBody InstallmentPurchaseDTO body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new InstallmentPlanResponseDTO(installmentService.createInstallment(body)));
    }

    @GetMapping("/{cardId}/installments")
    public ResponseEntity<List<InstallmentPlanResponseDTO>> listInstallments(@PathVariable String cardId) {
        return ResponseEntity.ok(installmentService.listActive(cardId));
    }

    @PostMapping("/limit-increase")
    public ResponseEntity<LimitIncreaseResponseDTO> requestLimitIncrease(@Valid @RequestBody RequestLimitIncreaseDTO body) {
        LimitIncreaseRequest limitRequest = limitIncreaseService.request(body);
        return ResponseEntity.status(HttpStatus.CREATED).body(new LimitIncreaseResponseDTO(limitRequest));
    }

    @GetMapping("/{cardId}/limit-requests")
    public ResponseEntity<List<LimitIncreaseResponseDTO>> listLimitRequests(@PathVariable String cardId) {
        return ResponseEntity.ok(limitIncreaseService.listByCard(cardId));
    }
}
