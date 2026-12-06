package com.beepbite.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ProductPersistenceTests {
    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductUnitRepository productUnitRepository;

    @Test
    void savesProductAndFindsItByBarcode() {
        Product product = new Product("Oat drink", "MANUAL", BaseUnit.MILLILITER);
        product.setBarcode("5901234123457");
        product.setBrand("BeepBite Foods");
        product.setCaloriesPer100(new BigDecimal("46.500"));
        product.setProteinPer100(new BigDecimal("1.200"));

        Product saved = productRepository.saveAndFlush(product);
        Product found = productRepository.findByBarcode("5901234123457").orElseThrow();

        assertNotNull(saved.getId());
        assertEquals("Oat drink", found.getName());
        assertEquals(BaseUnit.MILLILITER, found.getBaseUnit());
        assertEquals("BeepBite Foods", found.getBrand());
        assertEquals(new BigDecimal("46.500"), found.getCaloriesPer100());
        assertEquals(new BigDecimal("1.200"), found.getProteinPer100());
        assertNotNull(found.getCreatedAt());
        assertNotNull(found.getUpdatedAt());
    }

    @Test
    void savesAndFindsProductUnits() {
        Product product = new Product("Cheese", "MANUAL", BaseUnit.GRAM);
        product.setBarcode("5901234123458");
        product.addUnit(new ProductUnit("slice", new BigDecimal("20.000")));
        product.addUnit(new ProductUnit("block", new BigDecimal("100.000")));

        Product saved = productRepository.saveAndFlush(product);
        List<ProductUnit> units = productUnitRepository.findAllByProduct_IdOrderByName(saved.getId());

        assertEquals(2, units.size());
        assertEquals(List.of("block", "slice"), units.stream().map(ProductUnit::getName).toList());
        assertEquals(new BigDecimal("20.000"), units.get(1).getAmount());
        assertTrue(units.stream().allMatch(unit -> unit.getProduct().getId().equals(saved.getId())));
    }
}