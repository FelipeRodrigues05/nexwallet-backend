package dev.labs.nexwallet.pix.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdatePixContactDTO(@NotBlank String alias) {}
