package dev.labs.nexwallet.limit.model;

import dev.labs.nexwallet.limit.enums.LimitType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "operation_limits",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "limit_type"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OperationLimit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "limit_type")
    private LimitType limitType;

    private BigDecimal maxAmount;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
