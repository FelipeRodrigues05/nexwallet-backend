package dev.labs.nexwallet.investment.model;

import dev.labs.nexwallet.investment.enums.ProductType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "investment_products")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class InvestmentProduct {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Enumerated(EnumType.STRING)
    private ProductType type;

    private BigDecimal annualRate;

    private BigDecimal cdiPercentage;

    private BigDecimal minimumAmount;

    private int minimumDaysToRedeem;

    private boolean irExempt;

    private boolean active = true;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
