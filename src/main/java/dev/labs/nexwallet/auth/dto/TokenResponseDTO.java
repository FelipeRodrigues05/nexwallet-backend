package dev.labs.nexwallet.auth.dto;

public record TokenResponseDTO(
        String accessToken,
        String tokenType,
        long expiresIn
) {}
