package dev.labs.nexwallet.domain.repository;

import dev.labs.nexwallet.domain.enums.account.AccountStatusEnum;
import dev.labs.nexwallet.domain.enums.account.AccountTypeEnum;
import dev.labs.nexwallet.domain.model.Account;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    Optional<Account> findByNumber(String number);

    boolean existsByNumber(String number);

    boolean existsByUserIdAndType(Long userId, AccountTypeEnum type);

    Optional<Account> findFirstByUserIdAndType(Long userId, AccountTypeEnum type);

    Optional<List<Account>> findAllByType(AccountTypeEnum type);

    List<Account> findAllByTypeAndStatus(AccountTypeEnum type, AccountStatusEnum status);
}
