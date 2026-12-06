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
        product.setBarcode(Barcode.parse("5901234123457"));
        product.setBrand("BeepBite Foods");
        product.setCaloriesPer100(new BigDecimal("46.500"));
        product.setProteinPer100(new BigDecimal("1.200"));

        Product saved = productRepository.saveAndFlush(product);
        Product found = productRepository.findByBarcode(Barcode.parse("5901234123457")).orElseThrow();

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
        product.setBarcode(Barcode.parse("4006381333931"));
        product.addUnit(new ProductUnit("slice", new BigDecimal("20.000")));
        product.addUnit(new ProductUnit("block", new BigDecimal("100.000")));

        Product saved = productRepository.saveAndFlush(product);
        List<ProductUnit> units = productUnitRepository.findAllByProduct_IdOrderByName(saved.getId());

        assertEquals(2, units.size());
        assertEquals(List.of("block", "slice"), units.stream().map(ProductUnit::getName).toList());
        assertEquals(new BigDecimal("20.000"), units.get(1).getAmount());
        assertTrue(units.stream().allMatch(unit -> unit.getProduct().getId().equals(saved.getId())));
    }

    @Test
    void persistsUpcAAsCanonicalEan13() {
        Product product = new Product("Corn flakes", "MANUAL", BaseUnit.GRAM);
        product.setBarcode(Barcode.parse("036000291452"));

        Product saved = productRepository.saveAndFlush(product);
        Product found = productRepository.findByBarcode(Barcode.parse("0036000291452")).orElseThrow();

        assertEquals("0036000291452", saved.getBarcode().value());
        assertEquals(saved.getId(), found.getId());
    }
}