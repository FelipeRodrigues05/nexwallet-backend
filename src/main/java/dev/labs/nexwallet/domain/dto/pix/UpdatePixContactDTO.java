package dev.labs.nexwallet.domain.dto.pix;

import jakarta.validation.constraints.NotBlank;

public record UpdatePixContactDTO(@NotBlank String alias) {}
