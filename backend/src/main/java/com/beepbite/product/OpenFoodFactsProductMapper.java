package com.beepbite.product;

import com.beepbite.product.exception.ProductProviderException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class OpenFoodFactsProductMapper {
    private static final BigDecimal SODIUM_TO_SALT_FACTOR = new BigDecimal("2.5");

    public Product toProduct(Barcode barcode, OffProduct offProduct) {
        String productName = offProduct.productName() == null ? "" : offProduct.productName().strip();
        if (productName.isEmpty()) {
            throw new ProductProviderException("Open Food Facts product has no name");
        }

        BaseUnit baseUnit = parseBaseUnit(offProduct.productQuantityUnit());
        Nutriments nutriments = offProduct.nutriments();
        Product product = new Product(productName, "OPENFOODFACTS", baseUnit);
        product.setBarcode(barcode);
        product.setBrand(offProduct.brands());

        if (nutriments == null) {
            product.setIncomplete(true);
            return product;
        }

        product.setCaloriesPer100(select(nutriments.energyKcalPer100g(), nutriments.energyKcalPer100ml(), baseUnit));
        product.setProteinPer100(select(nutriments.proteinPer100g(), nutriments.proteinPer100ml(), baseUnit));
        product.setFatPer100(select(nutriments.fatPer100g(), nutriments.fatPer100ml(), baseUnit));
        product.setCarbohydratesPer100(
                select(nutriments.carbohydratesPer100g(), nutriments.carbohydratesPer100ml(), baseUnit));
        BigDecimal salt = select(nutriments.saltPer100g(), nutriments.saltPer100ml(), baseUnit);
        if (salt == null) {
            BigDecimal sodium = select(nutriments.sodiumPer100g(), nutriments.sodiumPer100ml(), baseUnit);
            if (sodium != null) {
                salt = sodium.multiply(SODIUM_TO_SALT_FACTOR);
            }
        }
        product.setSaltPer100(salt);
        product.setWaterPer100(select(nutriments.waterPer100g(), nutriments.waterPer100ml(), baseUnit));
        product.setSugarsPer100(select(nutriments.sugarsPer100g(), nutriments.sugarsPer100ml(), baseUnit));
        product.setSaturatedFatPer100(
                select(nutriments.saturatedFatPer100g(), nutriments.saturatedFatPer100ml(), baseUnit));
        product.setFiberPer100(select(nutriments.fiberPer100g(), nutriments.fiberPer100ml(), baseUnit));
        product.setIncomplete(product.getCaloriesPer100() == null
                || product.getProteinPer100() == null
                || product.getFatPer100() == null
                || product.getCarbohydratesPer100() == null);
        return product;
    }

    private static BaseUnit parseBaseUnit(String unit) {
        if (unit == null) {
            return BaseUnit.GRAM;
        }
        return switch (unit.strip().toLowerCase(Locale.ROOT)) {
            case "ml", "milliliter", "milliliters", "millilitre", "millilitres" -> BaseUnit.MILLILITER;
            default -> BaseUnit.GRAM;
        };
    }

    private static BigDecimal select(BigDecimal per100g, BigDecimal per100ml, BaseUnit baseUnit) {
        return baseUnit == BaseUnit.MILLILITER ? per100ml : per100g;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ApiResponse(Integer status, @JsonProperty("product") OffProduct product) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OffProduct(
            @JsonProperty("product_name") String productName,
            String brands,
            @JsonProperty("product_quantity_unit") String productQuantityUnit,
            Nutriments nutriments) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Nutriments(
            @JsonProperty("energy-kcal_100g") BigDecimal energyKcalPer100g,
            @JsonProperty("energy-kcal_100ml") BigDecimal energyKcalPer100ml,
            @JsonProperty("proteins_100g") BigDecimal proteinPer100g,
            @JsonProperty("proteins_100ml") BigDecimal proteinPer100ml,
            @JsonProperty("fat_100g") BigDecimal fatPer100g,
            @JsonProperty("fat_100ml") BigDecimal fatPer100ml,
            @JsonProperty("carbohydrates_100g") BigDecimal carbohydratesPer100g,
            @JsonProperty("carbohydrates_100ml") BigDecimal carbohydratesPer100ml,
            @JsonProperty("salt_100g") BigDecimal saltPer100g,
            @JsonProperty("salt_100ml") BigDecimal saltPer100ml,
            @JsonProperty("sodium_100g") BigDecimal sodiumPer100g,
            @JsonProperty("sodium_100ml") BigDecimal sodiumPer100ml,
            @JsonProperty("water_100g") BigDecimal waterPer100g,
            @JsonProperty("water_100ml") BigDecimal waterPer100ml,
            @JsonProperty("sugars_100g") BigDecimal sugarsPer100g,
            @JsonProperty("sugars_100ml") BigDecimal sugarsPer100ml,
            @JsonProperty("saturated-fat_100g") BigDecimal saturatedFatPer100g,
            @JsonProperty("saturated-fat_100ml") BigDecimal saturatedFatPer100ml,
            @JsonProperty("fiber_100g") BigDecimal fiberPer100g,
            @JsonProperty("fiber_100ml") BigDecimal fiberPer100ml) {
    }
}