package com.beepbite.targets;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** A target for one nutrient and period. At least one of min and max is set. */
@Entity
@Table(name = "target")
public class Target {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Nutrient nutrient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TargetPeriod period;

    @Column(name = "min_value", precision = 10, scale = 2)
    private BigDecimal minValue;

    @Column(name = "max_value", precision = 10, scale = 2)
    private BigDecimal maxValue;

    protected Target() {
    }

    public Target(Nutrient nutrient, TargetPeriod period) {
        this.nutrient = nutrient;
        this.period = period;
    }

    public Long getId() {
        return id;
    }

    public Nutrient getNutrient() {
        return nutrient;
    }

    public TargetPeriod getPeriod() {
        return period;
    }

    public BigDecimal getMinValue() {
        return minValue;
    }

    public BigDecimal getMaxValue() {
        return maxValue;
    }

    public void setBounds(BigDecimal minValue, BigDecimal maxValue) {
        this.minValue = minValue;
        this.maxValue = maxValue;
    }
}
