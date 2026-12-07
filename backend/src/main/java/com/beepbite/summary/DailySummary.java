package com.beepbite.summary;

import com.beepbite.targets.Nutrient;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * What was consumed on one day, nutrient by nutrient, against the daily targets. {@code timezone}
 * is the configured zone the day is counted in, so clients show times in the same zone.
 */
public record DailySummary(LocalDate date, String timezone, long entryCount, List<NutrientSummary> nutrients) {

    /**
     * {@code consumed} is in kcal for calories, otherwise in grams. {@code entriesWithoutValue}
     * counts the day's entries whose product does not give this nutrient, so the total may be low.
     */
    public record NutrientSummary(
            Nutrient nutrient,
            BigDecimal consumed,
            BigDecimal min,
            BigDecimal max,
            TargetStatus status,
            long entriesWithoutValue) {
    }
}
