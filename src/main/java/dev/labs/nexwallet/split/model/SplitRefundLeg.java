package dev.labs.nexwallet.split.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * One account's share of a refund. When the recipient could not pay, the primary paid it:
 * {@code debitedAmount} is zero and {@code coveredAmount} is what the recipient owes the primary.
 */
@Entity
@Table(name = "split_refund_legs")
@Getter
@Setter
@NoArgsConstructor
public class SplitRefundLeg {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "refund_id")
    private SplitRefund refund;

    @Column(name = "recipient_account_id", nullable = false)
    private Long recipientAccountId;

    @Column(name = "share_amount", precision = 10, scale = 2, nullable = false)
    private BigDecimal shareAmount;

    @Column(name = "debited_amount", precision = 10, scale = 2, nullable = false)
    private BigDecimal debitedAmount;

    @Column(name = "covered_amount", precision = 10, scale = 2, nullable = false)
    private BigDecimal coveredAmount;

    @Column(name = "primary_recipient", nullable = false)
    private boolean primaryRecipient;
}
