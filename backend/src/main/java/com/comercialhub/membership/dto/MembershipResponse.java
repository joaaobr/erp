package com.comercialhub.membership.dto;

import com.comercialhub.membership.CompanyMembership;
import com.comercialhub.membership.MembershipRole;
import com.comercialhub.membership.MembershipStatus;

import java.time.Instant;
import java.util.UUID;

public record MembershipResponse(
        UUID id,
        UUID userId,
        String userName,
        String userEmail,
        MembershipRole role,
        MembershipStatus status,
        Instant createdAt
) {

    public static MembershipResponse from(CompanyMembership membership) {
        return new MembershipResponse(
                membership.getId(),
                membership.getUser().getId(),
                membership.getUser().getName(),
                membership.getUser().getEmail(),
                membership.getRole(),
                membership.getStatus(),
                membership.getCreatedAt()
        );
    }
}
