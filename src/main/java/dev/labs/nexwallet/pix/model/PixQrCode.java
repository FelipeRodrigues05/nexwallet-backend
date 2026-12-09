package dev.labs.nexwallet.pix.model;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.pix.enums.PixQrCodeType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "pix_qr_codes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PixQrCode {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @Enumerated(EnumType.STRING)
    private PixQrCodeType type;

    private String pixKey;

    private BigDecimal amount;

    private String description;

    @Column(length = 2048)
    private String payload;

    private boolean active = true;

    private LocalDateTime expiresAt;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
