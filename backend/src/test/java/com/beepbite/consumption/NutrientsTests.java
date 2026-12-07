package com.beepbite.consumption;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.beepbite.product.BaseUnit;
import com.beepbite.product.Product;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class NutrientsTests {
    @Test
    void scalesPer100ValuesToTheEatenAmount() {
        Product cheese = new Product("Cheese", "MANUAL", BaseUnit.GRAM);
        cheese.setCaloriesPer100(new BigDecimal("350"));
        cheese.setProteinPer100(new BigDecimal("25"));
        cheese.setSaltPer100(new BigDecimal("1.8"));

        Nutrients nutrients = Nutrients.of(cheese, new BigDecimal("30"));

        assertEquals(new BigDecimal("105.00"), nutrients.calories());
        assertEquals(new BigDecimal("7.50"), nutrients.protein());
        assertEquals(new BigDecimal("0.54"), nutrients.salt());
    }

    @Test
    void leavesMissingNutrientsNull() {
        Nutrients nutrients = Nutrients.of(new Product("Unknown", "MANUAL", BaseUnit.GRAM), new BigDecimal("50"));

        assertNull(nutrients.calories());
        assertNull(nutrients.fiber());
    }

    @Test
    void roundsToTwoDecimals() {
        Product drink = new Product("Drink", "MANUAL", BaseUnit.MILLILITER);
        drink.setSugarsPer100(new BigDecimal("4.7"));

        assertEquals(new BigDecimal("1.57"), Nutrients.of(drink, new BigDecimal("33.333")).sugars());
    }
}
