package com.beepbite.summary;

import java.math.BigDecimal;

/** How a consumed amount compares with its target. */
public enum TargetStatus {
    NO_TARGET,
    BELOW_MIN,
    IN_RANGE,
    ABOVE_MAX;

    /** Below the min or above the max. Exactly at a bound counts as in range. */
    static TargetStatus of(BigDecimal consumed, BigDecimal min, BigDecimal max) {
        if (min == null && max == null) {
            return NO_TARGET;
        }
        if (min != null && consumed.compareTo(min) < 0) {
            return BELOW_MIN;
        }
        if (max != null && consumed.compareTo(max) > 0) {
            return ABOVE_MAX;
        }
        return IN_RANGE;
    }
}
