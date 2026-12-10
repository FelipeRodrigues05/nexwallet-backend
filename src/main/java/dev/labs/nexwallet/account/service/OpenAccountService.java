package dev.labs.nexwallet.account.service;

import dev.labs.nexwallet.account.dto.OpenAccountDTO;
import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.messaging.AccountEventPublisher;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.repository.AccountRepository;
import dev.labs.nexwallet.common.exception.AccountTypeAlreadyExistsException;
import dev.labs.nexwallet.common.utils.AccountNumberGenerator;
import dev.labs.nexwallet.user.model.User;
import dev.labs.nexwallet.user.service.FindUserService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class OpenAccountService {

    private static final Logger log = LoggerFactory.getLogger(OpenAccountService.class);

    private final AccountRepository accountRepository;
    private final AccountNumberGenerator accountNumberGenerator;
    private final FindUserService findUserService;
    private final AccountEventPublisher accountEventPublisher;

    @Transactional
    public Account open(OpenAccountDTO data) {
        User user = findUserService.getById(data.userId());

        if (accountRepository.existsByUserIdAndType(user.getId(), data.type())) {
            throw new AccountTypeAlreadyExistsException(
                    String.format("User already has a %s account", data.type())
            );
        }

        Account account = new Account();
        account.setBalance(BigDecimal.ZERO);
        account.setUser(user);
        account.setType(data.type());
        account.setStatus(AccountStatusEnum.ACTIVE);

        String generatedNumber;
        do {
            generatedNumber = accountNumberGenerator.generateAccount();
        } while (accountRepository.existsByNumber(generatedNumber));

        account.setNumber(generatedNumber);

        Account saved = accountRepository.saveAndFlush(account);
        accountEventPublisher.opened(saved);
        log.info("Account opened: type={} userId={} accountId={}", data.type(), data.userId(), saved.getId());
        return saved;
    }
}
