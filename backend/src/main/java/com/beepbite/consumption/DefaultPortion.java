package com.beepbite.consumption;

import com.beepbite.product.ProductUnit;
import java.math.BigDecimal;

/**
 * The portion offered for a new entry: the last quantity and unit used for the product, else one
 * serving, else 100 g or ml. {@code unitId} and {@code unitName} are null for g or ml, and
 * {@code amount} is the portion in g or ml.
 */
public record DefaultPortion(BigDecimal quantity, Long unitId, String unitName, BigDecimal amount) {

    static DefaultPortion of(BigDecimal quantity, ProductUnit unit) {
        return new DefaultPortion(
                quantity,
                unit == null ? null : unit.getId(),
                unit == null ? null : unit.getName(),
                Portions.amount(quantity, unit));
    }
}
