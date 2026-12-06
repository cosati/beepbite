package com.beepbite.product;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductUnitRepository extends JpaRepository<ProductUnit, Long> {
    List<ProductUnit> findAllByProduct_IdOrderByName(Long productId);
}