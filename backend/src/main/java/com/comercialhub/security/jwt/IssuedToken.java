package com.comercialhub.security.jwt;

import java.time.Instant;

public record IssuedToken(
        String token,
        Instant expiresAt,
        long expiresInSeconds
) {
}
