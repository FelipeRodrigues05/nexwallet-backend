package dev.labs.nexwallet.card.enums;

public enum CardStatus {
    ACTIVE, BLOCKED, CANCELED, EXPIRED;

    public boolean isUsable() {
        return this == ACTIVE;
    }
}
