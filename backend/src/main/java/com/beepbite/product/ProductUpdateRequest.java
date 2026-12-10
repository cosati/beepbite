package com.beepbite.product;

import java.math.BigDecimal;
import java.util.List;

/**
 * Replaces a product's values and named units. Nutrients are per 100 g or 100 ml of the base unit,
 * null when unknown. {@code baseUnit} is optional and must be the product's own: it cannot change.
 * The barcode is not changed here.
 */
public record ProductUpdateRequest(
        String name,
        String brand,
        BaseUnit baseUnit,
        BigDecimal caloriesPer100,
        BigDecimal proteinPer100,
        BigDecimal fatPer100,
        BigDecimal carbohydratesPer100,
        BigDecimal saltPer100,
        BigDecimal waterPer100,
        BigDecimal sugarsPer100,
        BigDecimal saturatedFatPer100,
        BigDecimal fiberPer100,
        BigDecimal servingSize,
        List<Unit> units) implements ProductValues {

    /**
     * A named portion. With an {@code id}, an existing unit of the product (renamed or with a new
     * amount). Without, a new unit. Existing units left out are removed.
     */
    public record Unit(Long id, String name, BigDecimal amount) {
    }
}
