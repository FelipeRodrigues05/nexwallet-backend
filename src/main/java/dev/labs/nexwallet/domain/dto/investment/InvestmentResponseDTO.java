package dev.labs.nexwallet.domain.dto.investment;

import dev.labs.nexwallet.domain.enums.account.AccountStatusEnum;
import dev.labs.nexwallet.domain.enums.account.AccountTypeEnum;
import dev.labs.nexwallet.domain.model.Account;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvestmentResponseDTO {
    private Long id;
    private String number;
    private AccountTypeEnum type;
    private BigDecimal balance;
    private AccountStatusEnum status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public InvestmentResponseDTO(Account account) {
        this.id = account.getId();
        this.number = account.getNumber();
        this.type = account.getType();
        this.balance = account.getBalance();
        this.status = account.getStatus();
        this.createdAt = account.getCreatedAt();
        this.updatedAt = account.getUpdatedAt();
    }
}
