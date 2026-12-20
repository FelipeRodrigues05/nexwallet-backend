package dev.labs.nexwallet.split.model;

import dev.labs.nexwallet.split.enums.ChargeType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One recipient's share of a charge: a percentage or a fixed amount, never both. */
@Entity
@Table(name = "charge_split_rules")
@Getter
@Setter
@NoArgsConstructor
public class SplitRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "charge_type", nullable = false)
    private ChargeType chargeType;

    @Column(name = "charge_id", nullable = false)
    private String chargeId;

    @Column(name = "recipient_account_id", nullable = false)
    private Long recipientAccountId;

    @Column(precision = 5, scale = 2)
    private BigDecimal percentage;

    @Column(name = "fixed_amount", precision = 10, scale = 2)
    private BigDecimal fixedAmount;

    @Column(nullable = false)
    private int position;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
