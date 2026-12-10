package com.beepbite.product;

import java.math.BigDecimal;

/**
 * The values a user enters for a product, shared by creating and editing it. Nutrients are per
 * 100 g or 100 ml of the base unit, null when unknown.
 */
interface ProductValues {
    String name();

    String brand();

    BigDecimal caloriesPer100();

    BigDecimal proteinPer100();

    BigDecimal fatPer100();

    BigDecimal carbohydratesPer100();

    BigDecimal saltPer100();

    BigDecimal waterPer100();

    BigDecimal sugarsPer100();

    BigDecimal saturatedFatPer100();

    BigDecimal fiberPer100();

    BigDecimal servingSize();
}
