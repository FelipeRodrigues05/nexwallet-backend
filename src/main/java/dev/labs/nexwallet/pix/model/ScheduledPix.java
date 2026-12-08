package dev.labs.nexwallet.pix.model;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.pix.enums.ScheduledPixStatus;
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
@Table(name = "scheduled_pix")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ScheduledPix {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_account_id")
    private Account fromAccount;

    private String pixKey;

    private BigDecimal amount;

    private String description;

    private LocalDate scheduledDate;

    @Enumerated(EnumType.STRING)
    private ScheduledPixStatus status = ScheduledPixStatus.PENDING;

    private LocalDateTime executedAt;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
