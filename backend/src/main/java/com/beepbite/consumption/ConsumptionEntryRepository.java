package com.beepbite.consumption;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsumptionEntryRepository extends JpaRepository<ConsumptionEntry, Long> {
    /** The most recently created entry for a product, which gives its default portion. */
    @EntityGraph(attributePaths = "unit")
    Optional<ConsumptionEntry> findFirstByProduct_IdOrderByIdDesc(Long productId);

    @EntityGraph(attributePaths = {"product", "unit"})
    List<ConsumptionEntry> findAllByConsumedAtGreaterThanEqualAndConsumedAtLessThanOrderByConsumedAtAscIdAsc(
            Instant from, Instant to);
}
