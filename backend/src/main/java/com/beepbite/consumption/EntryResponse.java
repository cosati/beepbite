package com.beepbite.consumption;

import com.beepbite.product.BaseUnit;
import com.beepbite.product.Product;
import com.beepbite.product.ProductUnit;
import java.math.BigDecimal;
import java.time.Instant;

/** An entry with its nutrients, computed from the product's current data. */
public record EntryResponse(
        Long id,
        Instant consumedAt,
        ProductSummary product,
        BigDecimal quantity,
        UnitSummary unit,
        BigDecimal amount,
        String mealLabel,
        Nutrients nutrients) {

    public record ProductSummary(Long id, String name, String brand, BaseUnit baseUnit) {
    }

    public record UnitSummary(Long id, String name, BigDecimal amount) {
    }

    static EntryResponse from(ConsumptionEntry entry) {
        Product product = entry.getProduct();
        ProductUnit unit = entry.getUnit();
        return new EntryResponse(
                entry.getId(),
                entry.getConsumedAt(),
                new ProductSummary(product.getId(), product.getName(), product.getBrand(), product.getBaseUnit()),
                entry.getQuantity(),
                unit == null ? null : new UnitSummary(unit.getId(), unit.getName(), unit.getAmount()),
                entry.getAmount(),
                entry.getMealLabel(),
                Nutrients.of(product, entry.getAmount()));
    }
}
