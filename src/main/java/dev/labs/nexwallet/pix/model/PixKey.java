package dev.labs.nexwallet.pix.model;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.pix.enums.PixKeyType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "pix_keys")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class PixKey {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PixKeyType type;

    @Column(name = "pix_key", nullable = false, unique = true)
    private String key;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
