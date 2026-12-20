package dev.labs.nexwallet.split.model;

import dev.labs.nexwallet.split.enums.ChargeType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** A refund of a split payment back to its payer, taken from the recipients in proportion. */
@Entity
@Table(name = "split_refunds")
@Getter
@Setter
@NoArgsConstructor
public class SplitRefund {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "charge_type", nullable = false)
    private ChargeType chargeType;

    @Column(name = "charge_id", nullable = false)
    private String chargeId;

    @Column(name = "payment_reference", nullable = false)
    private String paymentReference;

    @Column(name = "payer_account_id", nullable = false)
    private Long payerAccountId;

    @Column(name = "primary_account_id", nullable = false)
    private Long primaryAccountId;

    @Column(precision = 10, scale = 2, nullable = false)
    private BigDecimal amount;

    private String reason;

    @OneToMany(mappedBy = "refund", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<SplitRefundLeg> legs = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public void addLeg(SplitRefundLeg leg) {
        leg.setRefund(this);
        legs.add(leg);
    }
}
