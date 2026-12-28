package com.comercialhub.sale;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface SaleItemRepository extends JpaRepository<SaleItem, UUID> {

    List<SaleItem> findAllBySaleIdOrderByProductIdAsc(UUID saleId);

    @Query("""
            select si.saleId, count(si)
            from SaleItem si
            where si.saleId in :saleIds
            group by si.saleId
            """)
    List<Object[]> countBySaleIds(@Param("saleIds") Collection<UUID> saleIds);

    @Query("""
            select si.productId, sum(si.quantity), sum(si.lineTotal)
            from SaleItem si, Sale s
            where si.saleId = s.id
              and s.companyId = :companyId
              and s.status = :status
              and s.soldAt between :from and :to
            group by si.productId
            order by sum(si.quantity) desc, sum(si.lineTotal) desc
            """)
    List<Object[]> salesByProduct(@Param("companyId") UUID companyId,
                                  @Param("status") SaleStatus status,
                                  @Param("from") Instant from,
                                  @Param("to") Instant to,
                                  Pageable pageable);
}
