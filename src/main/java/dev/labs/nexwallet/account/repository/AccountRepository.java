package dev.labs.nexwallet.account.repository;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    // The owner is read by card and PIX responses; load it with the account (one join).
    @Override
    @EntityGraph(attributePaths = "user")
    Optional<Account> findById(Long id);

    Optional<Account> findByNumber(String number);
    boolean existsByNumber(String number);
    boolean existsByUserIdAndType(Long userId, AccountTypeEnum type);
    Optional<Account> findFirstByUserIdAndType(Long userId, AccountTypeEnum type);
    List<Account> findByTypeAndStatusAndIdGreaterThanOrderByIdAsc(AccountTypeEnum type, AccountStatusEnum status, Long id, Limit limit);
    List<Account> findByUserId(Long userId);
}
