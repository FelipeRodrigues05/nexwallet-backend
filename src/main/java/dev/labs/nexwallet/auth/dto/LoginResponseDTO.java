package dev.labs.nexwallet.auth.dto;

import dev.labs.nexwallet.user.dto.UserResponseDTO;

public record LoginResponseDTO(
        String accessToken,
        String tokenType,
        long expiresIn,
        UserResponseDTO user
) {}
