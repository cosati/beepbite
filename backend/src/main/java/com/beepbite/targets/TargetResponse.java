package com.beepbite.targets;

import java.math.BigDecimal;

/** The target of one nutrient. Min and max are both null when no target is set. */
public record TargetResponse(Nutrient nutrient, BigDecimal min, BigDecimal max) {
    static TargetResponse from(Target target) {
        return new TargetResponse(target.getNutrient(), target.getMinValue(), target.getMaxValue());
    }

    static TargetResponse none(Nutrient nutrient) {
        return new TargetResponse(nutrient, null, null);
    }
}
