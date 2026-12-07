package com.beepbite.scan;

import com.beepbite.product.BaseUnit;
import com.beepbite.product.Product;
import java.math.BigDecimal;

/** Answer to a scan. {@code product} is set for {@code KNOWN} and {@code NEW}, otherwise null. */
public record ScanResponse(ScanResult result, String barcode, ScannedProduct product) {

    static ScanResponse withoutProduct(ScanResult result, String barcode) {
        return new ScanResponse(result, barcode, null);
    }

    static ScanResponse withProduct(ScanResult result, Product product) {
        return new ScanResponse(result, product.getBarcode().value(), ScannedProduct.from(product));
    }

    /** Product fields the client needs after a scan. Nutrients are per 100 g or 100 ml. */
    public record ScannedProduct(
            Long id,
            String name,
            String brand,
            BaseUnit baseUnit,
            BigDecimal caloriesPer100,
            BigDecimal proteinPer100,
            BigDecimal fatPer100,
            BigDecimal carbohydratesPer100,
            BigDecimal saltPer100,
            BigDecimal waterPer100,
            BigDecimal servingSize,
            boolean incomplete) {

        static ScannedProduct from(Product product) {
            return new ScannedProduct(
                    product.getId(),
                    product.getName(),
                    product.getBrand(),
                    product.getBaseUnit(),
                    product.getCaloriesPer100(),
                    product.getProteinPer100(),
                    product.getFatPer100(),
                    product.getCarbohydratesPer100(),
                    product.getSaltPer100(),
                    product.getWaterPer100(),
                    product.getServingSize(),
                    product.isIncomplete());
        }
    }
}
