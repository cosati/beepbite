package com.beepbite.product;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductUnitRepository extends JpaRepository<ProductUnit, Long> {
    List<ProductUnit> findAllByProduct_IdOrderByName(Long productId);

    // Entries keep their amount in g or ml (quantity times the unit's amount). These queries keep
    // them in step when a unit changes. They use SQL, so the product package needs no entry classes.

    @Query(nativeQuery = true, value = "SELECT COUNT(*) FROM consumption_entry WHERE unit_id = :unitId")
    long countEntriesUsing(@Param("unitId") long unitId);

    @Query(nativeQuery = true,
            value = "SELECT COALESCE(MAX(quantity), 0) FROM consumption_entry WHERE unit_id = :unitId")
    BigDecimal largestEntryQuantity(@Param("unitId") long unitId);

    /** Recomputes the amount of every entry in the unit, rounded like a new entry (3 decimals). */
    @Modifying(flushAutomatically = true)
    @Query(nativeQuery = true,
            value = "UPDATE consumption_entry SET amount = ROUND(quantity * :amount, 3) WHERE unit_id = :unitId")
    int updateEntryAmounts(@Param("unitId") long unitId, @Param("amount") BigDecimal amount);
}
