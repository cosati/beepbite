package com.beepbite.product;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/** A product with its named units. Nutrients are per 100 g or 100 ml. */
public record ProductResponse(
        Long id,
        String barcode,
        String name,
        String brand,
        String source,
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
        boolean incomplete,
        boolean userEdited,
        List<Unit> units) {

    public record Unit(Long id, String name, BigDecimal amount) {
    }

    public static ProductResponse from(Product product) {
        List<Unit> units = product.getUnits().stream()
                .sorted(Comparator.comparing(ProductUnit::getAmount).thenComparing(ProductUnit::getName))
                .map(unit -> new Unit(unit.getId(), unit.getName(), unit.getAmount()))
                .toList();
        return new ProductResponse(
                product.getId(),
                product.getBarcode() == null ? null : product.getBarcode().value(),
                product.getName(),
                product.getBrand(),
                product.getSource(),
                product.getBaseUnit(),
                product.getCaloriesPer100(),
                product.getProteinPer100(),
                product.getFatPer100(),
                product.getCarbohydratesPer100(),
                product.getSaltPer100(),
                product.getWaterPer100(),
                product.getSugarsPer100(),
                product.getSaturatedFatPer100(),
                product.getFiberPer100(),
                product.getServingSize(),
                product.isIncomplete(),
                product.isUserEdited(),
                units);
    }
}
