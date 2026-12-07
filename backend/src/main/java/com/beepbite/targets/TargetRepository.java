package com.beepbite.targets;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TargetRepository extends JpaRepository<Target, Long> {
    List<Target> findAllByPeriod(TargetPeriod period);

    Optional<Target> findByNutrientAndPeriod(Nutrient nutrient, TargetPeriod period);
}
