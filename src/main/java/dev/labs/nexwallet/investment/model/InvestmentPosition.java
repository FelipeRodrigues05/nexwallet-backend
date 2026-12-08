package dev.labs.nexwallet.investment.model;

import dev.labs.nexwallet.account.model.Account;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "investment_positions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class InvestmentPosition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private InvestmentProduct product;

    private BigDecimal investedAmount;

    private BigDecimal currentAmount;

    @CreationTimestamp
    private LocalDateTime appliedAt;

    private LocalDateTime redeemedAt;

    private boolean active = true;
}
