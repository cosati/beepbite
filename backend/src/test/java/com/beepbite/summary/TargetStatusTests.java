package com.beepbite.summary;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TargetStatusTests {
    private static final BigDecimal MIN = new BigDecimal("50");
    private static final BigDecimal MAX = new BigDecimal("100");

    @Test
    void withoutBoundsThereIsNoTarget() {
        assertEquals(TargetStatus.NO_TARGET, TargetStatus.of(new BigDecimal("70"), null, null));
    }

    @Test
    void comparesWithMinAndMax() {
        assertEquals(TargetStatus.BELOW_MIN, TargetStatus.of(new BigDecimal("49.99"), MIN, MAX));
        assertEquals(TargetStatus.IN_RANGE, TargetStatus.of(new BigDecimal("75"), MIN, MAX));
        assertEquals(TargetStatus.ABOVE_MAX, TargetStatus.of(new BigDecimal("100.01"), MIN, MAX));
    }

    @Test
    void boundsThemselvesAreInRange() {
        assertEquals(TargetStatus.IN_RANGE, TargetStatus.of(new BigDecimal("50.00"), MIN, MAX));
        assertEquals(TargetStatus.IN_RANGE, TargetStatus.of(new BigDecimal("100.00"), MIN, MAX));
    }

    @Test
    void worksWithOnlyOneBound() {
        assertEquals(TargetStatus.BELOW_MIN, TargetStatus.of(BigDecimal.ZERO, MIN, null));
        assertEquals(TargetStatus.IN_RANGE, TargetStatus.of(new BigDecimal("1000"), MIN, null));
        assertEquals(TargetStatus.IN_RANGE, TargetStatus.of(BigDecimal.ZERO, null, MAX));
        assertEquals(TargetStatus.ABOVE_MAX, TargetStatus.of(new BigDecimal("101"), null, MAX));
    }
}
