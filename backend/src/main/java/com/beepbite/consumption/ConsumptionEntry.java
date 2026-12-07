package com.beepbite.consumption;

import com.beepbite.product.Product;
import com.beepbite.product.ProductUnit;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "consumption_entry")
public class ConsumptionEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "consumed_at", nullable = false)
    private Instant consumedAt;

    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal quantity;

    /** Null when {@link #quantity} is in the product's base unit. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unit_id")
    private ProductUnit unit;

    /** The quantity in g or ml. */
    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal amount;

    @Column(name = "meal_label", length = 50)
    private String mealLabel;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ConsumptionEntry() {
    }

    public ConsumptionEntry(Product product) {
        this.product = product;
    }

    @PrePersist
    void setCreationTimestamps() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void updateTimestamp() {
        updatedAt = Instant.now();
    }

    /** Sets the portion and recomputes {@link #getAmount()}. */
    public void setPortion(BigDecimal quantity, ProductUnit unit) {
        this.quantity = quantity;
        this.unit = unit;
        this.amount = Portions.amount(quantity, unit);
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    public void setConsumedAt(Instant consumedAt) {
        this.consumedAt = consumedAt;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public ProductUnit getUnit() {
        return unit;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getMealLabel() {
        return mealLabel;
    }

    public void setMealLabel(String mealLabel) {
        this.mealLabel = mealLabel;
    }
}
