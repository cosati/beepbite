package com.beepbite.targets;

/**
 * A nutrient that can be summed and given a target. Calories are in kcal, everything else in
 * grams. The order is the order of the daily summary.
 */
public enum Nutrient {
    CALORIES("calories_per_100"),
    PROTEIN("protein_per_100"),
    FAT("fat_per_100"),
    CARBOHYDRATES("carbohydrates_per_100"),
    SALT("salt_per_100"),
    WATER("water_per_100"),
    SUGARS("sugars_per_100"),
    SATURATED_FAT("saturated_fat_per_100"),
    FIBER("fiber_per_100");

    private final String productColumn;

    Nutrient(String productColumn) {
        this.productColumn = productColumn;
    }

    /** The column of the {@code product} table that holds the value per 100 g or ml. */
    public String productColumn() {
        return productColumn;
    }
}
