package com.beepbite.product;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "product")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Convert(converter = BarcodeAttributeConverter.class)
    @Column(unique = true, length = 14)
    private Barcode barcode;

    @Column(nullable = false)
    private String name;

    private String brand;

    @Column(nullable = false, length = 32)
    private String source;

    @Column(name = "calories_per_100", precision = 10, scale = 3)
    private BigDecimal caloriesPer100;

    @Column(name = "protein_per_100", precision = 10, scale = 3)
    private BigDecimal proteinPer100;

    @Column(name = "fat_per_100", precision = 10, scale = 3)
    private BigDecimal fatPer100;

    @Column(name = "carbohydrates_per_100", precision = 10, scale = 3)
    private BigDecimal carbohydratesPer100;

    @Column(name = "salt_per_100", precision = 10, scale = 3)
    private BigDecimal saltPer100;

    @Column(name = "water_per_100", precision = 10, scale = 3)
    private BigDecimal waterPer100;

    @Column(name = "sugars_per_100", precision = 10, scale = 3)
    private BigDecimal sugarsPer100;

    @Column(name = "saturated_fat_per_100", precision = 10, scale = 3)
    private BigDecimal saturatedFatPer100;

    @Column(name = "fiber_per_100", precision = 10, scale = 3)
    private BigDecimal fiberPer100;

    @Enumerated(EnumType.STRING)
    @Column(name = "base_unit", nullable = false, length = 16)
    private BaseUnit baseUnit;

    @Column(name = "serving_size", precision = 10, scale = 3)
    private BigDecimal servingSize;

    @Column(nullable = false)
    private boolean incomplete;

    @Column(name = "user_edited", nullable = false)
    private boolean userEdited;

    @Column(name = "builtin_key", unique = true, length = 32, insertable = false, updatable = false)
    private String builtinKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProductUnit> units = new ArrayList<>();

    protected Product() {
    }

    public Product(String name, String source, BaseUnit baseUnit) {
        this.name = name;
        this.source = source;
        this.baseUnit = baseUnit;
    }

    public void addUnit(ProductUnit unit) {
        units.add(unit);
        unit.setProduct(this);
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

    public Long getId() {
        return id;
    }

    public Barcode getBarcode() {
        return barcode;
    }

    public void setBarcode(Barcode barcode) {
        this.barcode = barcode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public BigDecimal getCaloriesPer100() {
        return caloriesPer100;
    }

    public void setCaloriesPer100(BigDecimal caloriesPer100) {
        this.caloriesPer100 = caloriesPer100;
    }

    public BigDecimal getProteinPer100() {
        return proteinPer100;
    }

    public void setProteinPer100(BigDecimal proteinPer100) {
        this.proteinPer100 = proteinPer100;
    }

    public BigDecimal getFatPer100() {
        return fatPer100;
    }

    public void setFatPer100(BigDecimal fatPer100) {
        this.fatPer100 = fatPer100;
    }

    public BigDecimal getCarbohydratesPer100() {
        return carbohydratesPer100;
    }

    public void setCarbohydratesPer100(BigDecimal carbohydratesPer100) {
        this.carbohydratesPer100 = carbohydratesPer100;
    }

    public BigDecimal getSaltPer100() {
        return saltPer100;
    }

    public void setSaltPer100(BigDecimal saltPer100) {
        this.saltPer100 = saltPer100;
    }

    public BigDecimal getWaterPer100() {
        return waterPer100;
    }

    public void setWaterPer100(BigDecimal waterPer100) {
        this.waterPer100 = waterPer100;
    }

    public BigDecimal getSugarsPer100() {
        return sugarsPer100;
    }

    public void setSugarsPer100(BigDecimal sugarsPer100) {
        this.sugarsPer100 = sugarsPer100;
    }

    public BigDecimal getSaturatedFatPer100() {
        return saturatedFatPer100;
    }

    public void setSaturatedFatPer100(BigDecimal saturatedFatPer100) {
        this.saturatedFatPer100 = saturatedFatPer100;
    }

    public BigDecimal getFiberPer100() {
        return fiberPer100;
    }

    public void setFiberPer100(BigDecimal fiberPer100) {
        this.fiberPer100 = fiberPer100;
    }

    public BaseUnit getBaseUnit() {
        return baseUnit;
    }

    public void setBaseUnit(BaseUnit baseUnit) {
        this.baseUnit = baseUnit;
    }

    public BigDecimal getServingSize() {
        return servingSize;
    }

    public void setServingSize(BigDecimal servingSize) {
        this.servingSize = servingSize;
    }

    public boolean isIncomplete() {
        return incomplete;
    }

    public void setIncomplete(boolean incomplete) {
        this.incomplete = incomplete;
    }

    public boolean isUserEdited() {
        return userEdited;
    }

    public void setUserEdited(boolean userEdited) {
        this.userEdited = userEdited;
    }

    /** Marks the product incomplete when calories, protein, fat or carbohydrates are missing. */
    public void refreshIncomplete() {
        incomplete = caloriesPer100 == null
                || proteinPer100 == null
                || fatPer100 == null
                || carbohydratesPer100 == null;
    }

    /** Key of a product the app ships with (for example {@code WATER}), or null. */
    public String getBuiltinKey() {
        return builtinKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<ProductUnit> getUnits() {
        return units;
    }
}