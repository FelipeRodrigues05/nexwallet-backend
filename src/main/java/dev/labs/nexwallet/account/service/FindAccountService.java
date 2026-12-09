package dev.labs.nexwallet.account.service;

import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.repository.AccountRepository;
import dev.labs.nexwallet.common.exception.AccountNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FindAccountService {

    private final AccountRepository accountRepository;

    public Account getById(Long id) {
        return accountRepository.findById(id).orElseThrow(() -> new AccountNotFoundException(
                String.format("Account with ID %s not found", id)
        ));
    }

    public Account getByNumber(String number) {
        return accountRepository.findByNumber(number).orElseThrow(() -> new AccountNotFoundException(
                String.format("Account with NUMBER %s not found", number)
        ));
    }

    public Account getFirstByUserAndType(Long userId, AccountTypeEnum type) {
        return accountRepository.findFirstByUserIdAndType(userId, type).orElseThrow(() -> new AccountNotFoundException(
                String.format("No %s account found for user %s", type, userId)
        ));
    }
}
