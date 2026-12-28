package com.comercialhub.company.dto;

import com.comercialhub.company.Company;
import com.comercialhub.company.CompanyStatus;

import java.time.Instant;
import java.util.UUID;

public record CompanyResponse(
        UUID id,
        String name,
        String legalName,
        String document,
        String email,
        String phone,
        CompanyStatus status,
        Instant createdAt,
        Instant updatedAt
) {

    public static CompanyResponse from(Company company) {
        return new CompanyResponse(
                company.getId(),
                company.getName(),
                company.getLegalName(),
                company.getDocument(),
                company.getEmail(),
                company.getPhone(),
                company.getStatus(),
                company.getCreatedAt(),
                company.getUpdatedAt()
        );
    }
}
