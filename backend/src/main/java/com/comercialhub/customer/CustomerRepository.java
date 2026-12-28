package com.comercialhub.customer;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID>, JpaSpecificationExecutor<Customer> {

    Optional<Customer> findByIdAndCompanyId(UUID id, UUID companyId);

    boolean existsByCompanyIdAndDocument(UUID companyId, String document);

    boolean existsByCompanyIdAndDocumentAndIdNot(UUID companyId, String document, UUID id);

    List<Customer> findAllByCompanyIdAndIdIn(UUID companyId, Collection<UUID> ids);

    List<Customer> findAllByCompanyIdAndActiveTrueOrderByNameAsc(UUID companyId);
}
