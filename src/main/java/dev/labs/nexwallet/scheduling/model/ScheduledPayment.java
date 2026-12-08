package dev.labs.nexwallet.scheduling.model;

import dev.labs.nexwallet.scheduling.enums.ScheduledPaymentStatus;
import dev.labs.nexwallet.scheduling.enums.ScheduledPaymentType;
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
@Table(name = "scheduled_payments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ScheduledPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long fromAccountId;

    @Enumerated(EnumType.STRING)
    private ScheduledPaymentType type;

    private BigDecimal amount;

    private String targetIdentifier;

    private String description;

    private LocalDate scheduledDate;

    @Enumerated(EnumType.STRING)
    private ScheduledPaymentStatus status = ScheduledPaymentStatus.PENDING;

    private LocalDateTime executedAt;

    private String failureReason;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
