package com.comercialhub.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, UUID>,
        JpaSpecificationExecutor<InventoryMovement> {

    @Query("""
            select m.type, count(m), sum(m.quantity)
            from InventoryMovement m
            where m.companyId = :companyId
              and m.createdAt between :from and :to
            group by m.type
            order by m.type asc
            """)
    List<Object[]> summarizeByType(@Param("companyId") UUID companyId,
                                   @Param("from") Instant from,
                                   @Param("to") Instant to);
}
