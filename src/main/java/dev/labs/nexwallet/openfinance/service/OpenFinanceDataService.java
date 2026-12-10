package dev.labs.nexwallet.openfinance.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.openfinance.dto.AccountDataResponseDTO;
import dev.labs.nexwallet.openfinance.enums.ConsentStatus;
import dev.labs.nexwallet.openfinance.model.Consent;
import dev.labs.nexwallet.openfinance.repository.ConsentRepository;
import dev.labs.nexwallet.user.model.User;
import dev.labs.nexwallet.user.service.FindUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OpenFinanceDataService {

    private final ConsentRepository consentRepository;
    private final FindUserService findUserService;
    private final FindAccountService findAccountService;

    public List<AccountDataResponseDTO> getAccountData(String consentId, String clientId, Long userId) {
        Consent consent = consentRepository.findByIdAndClientId(consentId, clientId)
                .orElseThrow(() -> new IllegalArgumentException("Consent not found or unauthorized"));

        if (consent.getStatus() != ConsentStatus.AUTHORISED || consent.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Consent is not active or has expired");
        }

        boolean hasAccountsReadPermission = consent.getPermissions().contains("ACCOUNTS_READ");
        boolean hasBalancesReadPermission = consent.getPermissions().contains("BALANCES_READ");

        if (!hasAccountsReadPermission && !hasBalancesReadPermission) {
            throw new IllegalArgumentException("Consent does not have required permissions");
        }

        User user = findUserService.getById(userId);

        return user.getAccounts().stream()
                .map(account -> new AccountDataResponseDTO(
                        account.getId(),
                        account.getNumber(),
                        account.getType() != null ? account.getType().name() : null,
                        account.getBalance(),
                        user.getName()
                ))
                .toList();
    }
}
