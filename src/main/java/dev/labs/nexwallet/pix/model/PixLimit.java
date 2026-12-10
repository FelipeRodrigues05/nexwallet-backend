package dev.labs.nexwallet.pix.model;

import dev.labs.nexwallet.account.model.Account;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "pix_limits", uniqueConstraints = @UniqueConstraint(columnNames = "account_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PixLimit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    private BigDecimal dailyLimit = new BigDecimal("5000.00");

    private BigDecimal singleTransactionLimit = new BigDecimal("1000.00");

    private BigDecimal nightLimit = new BigDecimal("1000.00");

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
