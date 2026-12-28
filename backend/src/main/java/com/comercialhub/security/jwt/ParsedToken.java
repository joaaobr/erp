package com.comercialhub.security.jwt;

import java.time.Instant;
import java.util.UUID;

public record ParsedToken(
        UUID userId,
        UUID companyId,
        UUID membershipId,
        TokenType type,
        Instant expiresAt
) {
}
