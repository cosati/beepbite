package com.beepbite.consumption;

import com.beepbite.product.ProductUnit;
import java.math.BigDecimal;
import java.math.RoundingMode;

final class Portions {
    private Portions() {
    }

    /** A quantity in g or ml: the quantity times the unit's amount, or the quantity itself without a unit. */
    static BigDecimal amount(BigDecimal quantity, ProductUnit unit) {
        BigDecimal amount = unit == null ? quantity : quantity.multiply(unit.getAmount());
        return amount.setScale(3, RoundingMode.HALF_UP);
    }
}
