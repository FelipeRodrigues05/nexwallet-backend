package dev.labs.nexwallet.twofa.dto;

import jakarta.validation.constraints.NotNull;

public record SendOtpDTO(
        @NotNull Long userId
) {}
