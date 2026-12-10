package dev.labs.nexwallet.pix.model;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.pix.enums.PixSaqueType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "pix_saques")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PixSaque {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @Enumerated(EnumType.STRING)
    private PixSaqueType type;

    private BigDecimal totalAmount;

    private BigDecimal withdrawalAmount;

    private Long merchantAccountId;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
