package com.beepbite.consumption;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Creates or replaces an entry. {@code productId} is only read when creating. When creating,
 * {@code consumedAt} defaults to now and {@code quantity} to the product's default portion.
 * {@code unitId} null means the quantity is in g or ml.
 */
public record EntryRequest(
        Long productId,
        Instant consumedAt,
        BigDecimal quantity,
        Long unitId,
        String mealLabel) {
}
