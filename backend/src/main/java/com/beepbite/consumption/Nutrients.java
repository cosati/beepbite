package com.beepbite.consumption;

import com.beepbite.product.Product;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Nutrients in an eaten amount, computed from the product's current per-100 values. A nutrient
 * is null when the product does not give it. Salt, water and the macros are in grams, calories
 * in kcal.
 */
public record Nutrients(
        BigDecimal calories,
        BigDecimal protein,
        BigDecimal fat,
        BigDecimal carbohydrates,
        BigDecimal salt,
        BigDecimal water,
        BigDecimal sugars,
        BigDecimal saturatedFat,
        BigDecimal fiber) {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    static Nutrients of(Product product, BigDecimal amount) {
        return new Nutrients(
                scale(product.getCaloriesPer100(), amount),
                scale(product.getProteinPer100(), amount),
                scale(product.getFatPer100(), amount),
                scale(product.getCarbohydratesPer100(), amount),
                scale(product.getSaltPer100(), amount),
                scale(product.getWaterPer100(), amount),
                scale(product.getSugarsPer100(), amount),
                scale(product.getSaturatedFatPer100(), amount),
                scale(product.getFiberPer100(), amount));
    }

    private static BigDecimal scale(BigDecimal per100, BigDecimal amount) {
        if (per100 == null) {
            return null;
        }
        return per100.multiply(amount).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }
}
