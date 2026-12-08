package dev.labs.nexwallet.card.model;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.card.enums.CardStatus;
import dev.labs.nexwallet.card.enums.CardType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "cards")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Card {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @Enumerated(EnumType.STRING)
    private CardType cardType;

    @Enumerated(EnumType.STRING)
    private CardStatus cardStatus;

    private BigDecimal limitAvailable;
    private BigDecimal usedLimit;

    private String number;
    private String cvv;
    private LocalDate expirationDate;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @Override
    public String toString() {
        return "Card{id='" + id + "', cardType=" + cardType + ", cardStatus=" + cardStatus + ", expirationDate=" + expirationDate + "}";
    }
}
