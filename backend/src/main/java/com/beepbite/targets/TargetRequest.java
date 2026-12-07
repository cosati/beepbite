package com.beepbite.targets;

import java.math.BigDecimal;

/** New bounds for a target. Both null removes the target. */
public record TargetRequest(BigDecimal min, BigDecimal max) {
}
