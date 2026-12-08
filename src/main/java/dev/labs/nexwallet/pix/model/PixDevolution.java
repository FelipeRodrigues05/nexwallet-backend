package dev.labs.nexwallet.pix.model;

import dev.labs.nexwallet.pix.enums.PixDevolutionStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "pix_devolutions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PixDevolution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long originalTransferId;

    private Long requesterAccountId;

    private BigDecimal amount;

    private String reason;

    @Enumerated(EnumType.STRING)
    private PixDevolutionStatus status = PixDevolutionStatus.PENDING;

    private LocalDateTime reviewedAt;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
