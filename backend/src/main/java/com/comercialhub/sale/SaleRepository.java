package com.comercialhub.sale;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SaleRepository extends JpaRepository<Sale, UUID>, JpaSpecificationExecutor<Sale> {

    Optional<Sale> findByIdAndCompanyId(UUID id, UUID companyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sale s where s.id = :id and s.companyId = :companyId")
    Optional<Sale> findByIdAndCompanyIdForUpdate(@Param("id") UUID id, @Param("companyId") UUID companyId);

    List<Sale> findByCompanyIdAndCustomerIdOrderBySoldAtDesc(UUID companyId, UUID customerId);

    @Query("""
            select s.soldAt, s.total
            from Sale s
            where s.companyId = :companyId
              and s.status = :status
              and s.soldAt between :from and :to
            """)
    List<Object[]> findSalesPoints(@Param("companyId") UUID companyId,
                                   @Param("status") SaleStatus status,
                                   @Param("from") Instant from,
                                   @Param("to") Instant to);

    @Query("""
            select count(s), sum(s.total)
            from Sale s
            where s.companyId = :companyId
              and s.status = :status
              and s.soldAt between :from and :to
            """)
    List<Object[]> countAndTotalByStatus(@Param("companyId") UUID companyId,
                                         @Param("status") SaleStatus status,
                                         @Param("from") Instant from,
                                         @Param("to") Instant to);

    @Query("""
            select sum(s.subtotal), sum(s.discount), sum(s.total), count(s)
            from Sale s
            where s.companyId = :companyId
              and s.status = :status
              and s.soldAt between :from and :to
            """)
    List<Object[]> financialTotals(@Param("companyId") UUID companyId,
                                   @Param("status") SaleStatus status,
                                   @Param("from") Instant from,
                                   @Param("to") Instant to);

    @Query("""
            select s.paymentMethod, count(s), sum(s.total)
            from Sale s
            where s.companyId = :companyId
              and s.status = :status
              and s.soldAt between :from and :to
            group by s.paymentMethod
            order by sum(s.total) desc
            """)
    List<Object[]> totalsByPaymentMethod(@Param("companyId") UUID companyId,
                                         @Param("status") SaleStatus status,
                                         @Param("from") Instant from,
                                         @Param("to") Instant to);

    @Query("""
            select s.customerId, count(s), sum(s.total)
            from Sale s
            where s.companyId = :companyId
              and s.status = :status
              and s.soldAt between :from and :to
            group by s.customerId
            order by sum(s.total) desc
            """)
    List<Object[]> totalsByCustomer(@Param("companyId") UUID companyId,
                                    @Param("status") SaleStatus status,
                                    @Param("from") Instant from,
                                    @Param("to") Instant to);
}
