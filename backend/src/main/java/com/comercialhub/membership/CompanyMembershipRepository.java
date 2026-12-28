package com.comercialhub.membership;

import com.comercialhub.company.CompanyStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CompanyMembershipRepository extends JpaRepository<CompanyMembership, UUID> {

    @EntityGraph(attributePaths = {"company", "user"})
    Optional<CompanyMembership> findByCompany_IdAndUser_IdAndStatus(UUID companyId, UUID userId, MembershipStatus status);

    @EntityGraph(attributePaths = {"company", "user"})
    Optional<CompanyMembership> findByIdAndCompany_IdAndStatus(UUID id, UUID companyId, MembershipStatus status);

    @Query("""
            select m from CompanyMembership m
            join fetch m.user u
            where m.company.id = :companyId and m.status = :status
            order by lower(u.name) asc, u.email asc
            """)
    List<CompanyMembership> findAllByCompanyIdAndStatusWithUser(@Param("companyId") UUID companyId,
                                                                @Param("status") MembershipStatus status);

    @Query("""
            select m from CompanyMembership m
            join fetch m.company c
            where m.user.id = :userId
              and m.status = :membershipStatus
              and c.status = :companyStatus
            order by lower(c.name) asc, c.id asc
            """)
    List<CompanyMembership> findAccessibleCompanies(@Param("userId") UUID userId,
                                                    @Param("membershipStatus") MembershipStatus membershipStatus,
                                                    @Param("companyStatus") CompanyStatus companyStatus);

    long countByCompany_IdAndRoleAndStatus(UUID companyId, MembershipRole role, MembershipStatus status);
}
