package com.beepbite.product;

import java.math.BigDecimal;
import java.util.List;

/** A product the user enters by hand. Nutrients are per 100 g or 100 ml of {@code baseUnit}. */
public record ManualProductRequest(
        String name,
        String brand,
        String barcode,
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

    /** A named portion, such as "slice" = 20 g. {@code amount} is in the base unit. */
    public record Unit(String name, BigDecimal amount) {
    }
}
