package dev.labs.nexwallet.split.model;

import dev.labs.nexwallet.split.enums.ChargeType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** What one recipient received from one payment of a split charge. */
@Entity
@Table(name = "split_settlements")
@Getter
@Setter
@NoArgsConstructor
public class SplitSettlement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "charge_type", nullable = false)
    private ChargeType chargeType;

    @Column(name = "charge_id", nullable = false)
    private String chargeId;

    /** Identifies the payment: a boleto is paid once; a static QR code many times. */
    @Column(name = "payment_reference", nullable = false)
    private String paymentReference;

    @Column(name = "payer_account_id", nullable = false)
    private Long payerAccountId;

    @Column(name = "recipient_account_id", nullable = false)
    private Long recipientAccountId;

    @Column(precision = 10, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "primary_recipient", nullable = false)
    private boolean primaryRecipient;

    /** How much of this part has been refunded so far. */
    @Column(name = "refunded_amount", precision = 10, scale = 2, nullable = false)
    private BigDecimal refundedAmount = BigDecimal.ZERO;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
