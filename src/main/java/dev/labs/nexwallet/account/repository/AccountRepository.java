package dev.labs.nexwallet.account.repository;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    Optional<Account> findByNumber(String number);
    boolean existsByNumber(String number);
    boolean existsByUserIdAndType(Long userId, AccountTypeEnum type);
    Optional<Account> findFirstByUserIdAndType(Long userId, AccountTypeEnum type);
    List<Account> findAllByTypeAndStatus(AccountTypeEnum type, AccountStatusEnum status);
    List<Account> findByUserId(Long userId);
}
