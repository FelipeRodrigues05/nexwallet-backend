package dev.labs.nexwallet.transaction.model;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.transaction.enums.TransactionCategoryEnum;
import dev.labs.nexwallet.transaction.enums.TransactionStatusEnum;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "transactions")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @Enumerated(EnumType.STRING)
    private TransactionTypeEnum type;

    @Column(precision = 10, scale = 2)
    private BigDecimal amount;

    private String description;

    @Enumerated(EnumType.STRING)
    private TransactionCategoryEnum category;

    @Enumerated(EnumType.STRING)
    private TransactionStatusEnum status;

    private LocalDateTime executedAt;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
