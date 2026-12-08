package dev.labs.nexwallet.domain.http.controller;

import dev.labs.nexwallet.domain.dto.card.CardResponseDTO;
import dev.labs.nexwallet.domain.dto.card.CreateCardDTO;
import dev.labs.nexwallet.domain.dto.card.PurchaseDTO;
import dev.labs.nexwallet.domain.model.Card;
import dev.labs.nexwallet.domain.service.CardService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/card")
@RequiredArgsConstructor
public class CardController {
    private final CardService cardService;

    @PostMapping
    public ResponseEntity<CardResponseDTO> createCard(@Valid @RequestBody CreateCardDTO body) {
        Card card = this.cardService.createCard(body.accountId(), body.cardType());
        return ResponseEntity.status(HttpStatus.CREATED).body(new CardResponseDTO(card));
    }

    @GetMapping("/{accountId}")
    public ResponseEntity<List<CardResponseDTO>> listCards(@PathVariable Long accountId) {
        List<CardResponseDTO> cardList = this.cardService.listCards(accountId);

        return ResponseEntity.ok(cardList);
    }

    @PostMapping("/purchase")
    public ResponseEntity<Void> purchase(@Valid @RequestBody PurchaseDTO body) {
        this.cardService.processPayment(body);

        return ResponseEntity.ok().build();
    }
}
