package com.comercialhub.security.auth.dto;

import java.time.Instant;
import java.util.List;

public record LoginResponse(
        String selectionToken,
        String tokenType,
        long expiresInSeconds,
        Instant expiresAt,
        List<CompanyAccessResponse> companies
) {
}
