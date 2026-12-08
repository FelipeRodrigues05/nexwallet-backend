package dev.labs.nexwallet.pix.model;

import dev.labs.nexwallet.account.model.Account;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "pix_contacts")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class PixContact {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Column(nullable = false)
    private String alias;

    @Column(name = "pix_key", nullable = false)
    private String pixKey;

    @Column(nullable = false)
    private int transferCount = 0;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
