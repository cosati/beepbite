package com.beepbite.product;

import java.math.BigDecimal;

/** A product in a list, without its units and most nutrients. */
public record ProductListItem(
        Long id,
        String barcode,
        String name,
        String brand,
        String source,
        BaseUnit baseUnit,
        BigDecimal caloriesPer100,
        boolean userEdited,
        boolean builtin) {

    static ProductListItem from(Product product) {
        return new ProductListItem(
                product.getId(),
                product.getBarcode() == null ? null : product.getBarcode().value(),
                product.getName(),
                product.getBrand(),
                product.getSource(),
                product.getBaseUnit(),
                product.getCaloriesPer100(),
                product.isUserEdited(),
                product.getBuiltinKey() != null);
    }
}
