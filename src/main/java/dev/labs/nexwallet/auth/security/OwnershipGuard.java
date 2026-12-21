package dev.labs.nexwallet.auth.security;

import dev.labs.nexwallet.account.repository.AccountRepository;
import dev.labs.nexwallet.common.exception.AccessForbiddenException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.Set;

/**
 * Keeps a customer (a USER token) to their own accounts and data. Client tokens belong to
 * applications the back-office provisioned and are not restricted here.
 *
 * <p>The request is inspected where its ids arrive: path variables and query parameters
 * ({@link OwnershipInterceptor}) and the top-level fields of the JSON body
 * ({@link OwnershipBodyAdvice}). Ids named as below must belong to the user. Anything a
 * user token reaches must be verifiable this way; an endpoint keyed by an id whose owner is
 * not resolved here (a card, a bill...) is refused to user tokens until it is.
 */
public class OwnershipGuard {

    /** Ids of an account the caller acts from or on: it must be theirs. */
    static final Set<String> ACCOUNT_IDS = Set.of("accountId", "fromAccountId", "fromAccount", "payerAccountId",
            "issuerAccountId", "requesterAccountId");
    static final Set<String> USER_IDS = Set.of("userId");
    /** Path variables a user may use without owning them: lookups of public or self-scoped data. */
    static final Set<String> FREE_PATH_VARIABLES = Set.of("key", "code", "idempotencyKey");

    private final ObjectProvider<AccountRepository> accounts;

    public OwnershipGuard(ObjectProvider<AccountRepository> accounts) {
        this.accounts = accounts;
    }

    /** The user behind the request, if it was sent with a user token. */
    public Optional<NexPrincipal> currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof NexPrincipal p && p.isUser()) return Optional.of(p);
        return Optional.empty();
    }

    /** True if {@code name} is an id this guard checks. */
    static boolean isChecked(String name) {
        return ACCOUNT_IDS.contains(name) || USER_IDS.contains(name);
    }

    /** Checks one id against the user; does nothing for client tokens or a null value. */
    void check(NexPrincipal user, String name, Object value) {
        if (value == null) return;
        long id;
        try {
            id = Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            throw new AccessForbiddenException("Invalid " + name);
        }
        if (USER_IDS.contains(name)) {
            if (id != user.userId()) throw new AccessForbiddenException("Not your user");
            return;
        }
        boolean owned = accounts.getObject().findById(id)
                .map(a -> a.getUser() != null && a.getUser().getId() == user.userId())
                .orElse(false);
        // Not found and not yours look the same: ids of other customers are not revealed.
        if (!owned) throw new AccessForbiddenException("Not your account");
    }
}
