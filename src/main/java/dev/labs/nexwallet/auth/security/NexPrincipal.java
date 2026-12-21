package dev.labs.nexwallet.auth.security;

import java.security.Principal;

/**
 * Who sent a request. A USER token comes from /auth/login and stands for one customer; a
 * CLIENT token comes from /oauth/token and stands for an application the bank provisioned
 * (the app's backend, the back-office), which acts on behalf of any customer.
 *
 * <p>{@link #getName()} keeps the two apart wherever a caller is keyed by name (idempotency
 * keys, logs): a client named "5" is not user 5.
 */
public record NexPrincipal(Kind kind, String subject) implements Principal {

    public enum Kind { USER, CLIENT }

    public static NexPrincipal user(long userId) {
        return new NexPrincipal(Kind.USER, Long.toString(userId));
    }

    public static NexPrincipal client(String clientId) {
        return new NexPrincipal(Kind.CLIENT, clientId);
    }

    public boolean isUser() {
        return kind == Kind.USER;
    }

    public long userId() {
        if (!isUser()) throw new IllegalStateException("Not a user principal: " + subject);
        return Long.parseLong(subject);
    }

    @Override
    public String getName() {
        return isUser() ? "user:" + subject : subject;
    }
}
