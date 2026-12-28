package com.comercialhub.customer.dto;

import com.comercialhub.customer.Customer;

import java.time.Instant;
import java.util.UUID;

public record CustomerResponse(
        UUID id,
        UUID companyId,
        String name,
        String document,
        String phone,
        String email,
        String addressLine,
        String city,
        String state,
        String zipCode,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {

    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getCompanyId(),
                customer.getName(),
                customer.getDocument(),
                customer.getPhone(),
                customer.getEmail(),
                customer.getAddressLine(),
                customer.getCity(),
                customer.getState(),
                customer.getZipCode(),
                customer.isActive(),
                customer.getCreatedAt(),
                customer.getUpdatedAt()
        );
    }
}
