package com.beepbite.consumption;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.beepbite.common.BadRequestException;
import com.beepbite.common.NotFoundException;
import com.beepbite.product.BaseUnit;
import com.beepbite.product.Product;
import com.beepbite.product.ProductService;
import com.beepbite.product.ProductUnit;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ConsumptionServiceTests {
    private static final Instant NOW = Instant.parse("2026-12-07T08:30:00Z");
    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");

    private final ConsumptionEntryRepository entryRepository = mock(ConsumptionEntryRepository.class);
    private final ProductService productService = mock(ProductService.class);
    private final ConsumptionService service = new ConsumptionService(
            entryRepository, productService, Clock.fixed(NOW, ZoneOffset.UTC), WARSAW);

    private Product cheese;
    private ProductUnit slice;

    @BeforeEach
    void setUp() {
        cheese = new Product("Cheese", "MANUAL", BaseUnit.GRAM);
        ReflectionTestUtils.setField(cheese, "id", 7L);
        cheese.setProteinPer100(new BigDecimal("25"));
        slice = new ProductUnit("slice", new BigDecimal("20"));
        ReflectionTestUtils.setField(slice, "id", 70L);
        cheese.addUnit(slice);
        when(productService.findProduct(7L)).thenReturn(cheese);
        when(entryRepository.findFirstByProduct_IdOrderByIdDesc(7L)).thenReturn(Optional.empty());
        when(entryRepository.save(any(ConsumptionEntry.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(entryRepository.saveAndFlush(any(ConsumptionEntry.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsAnEntryInANamedUnitAndComputesItsNutrients() {
        EntryResponse entry = service.create(new EntryRequest(
                7L, Instant.parse("2026-12-07T07:00:00Z"), new BigDecimal("2"), 70L, " breakfast "));

        assertEquals(new BigDecimal("40.000"), entry.amount());
        assertEquals("slice", entry.unit().name());
        assertEquals("breakfast", entry.mealLabel());
        assertEquals(new BigDecimal("10.00"), entry.nutrients().protein());
        assertEquals(Instant.parse("2026-12-07T07:00:00Z"), entry.consumedAt());
    }

    @Test
    void defaultsTheTimeToNow() {
        EntryResponse entry = service.create(new EntryRequest(7L, null, new BigDecimal("50"), null, null));

        assertEquals(NOW, entry.consumedAt());
        assertEquals(new BigDecimal("50.000"), entry.amount());
        assertNull(entry.unit());
        assertNull(entry.mealLabel());
    }

    @Test
    void defaultPortionIsTheLastQuantityAndUnitUsed() {
        ConsumptionEntry last = new ConsumptionEntry(cheese);
        last.setPortion(new BigDecimal("3"), slice);
        when(entryRepository.findFirstByProduct_IdOrderByIdDesc(7L)).thenReturn(Optional.of(last));

        DefaultPortion portion = service.defaultPortion(7L);
        EntryResponse entry = service.create(new EntryRequest(7L, null, null, null, null));

        assertEquals(new DefaultPortion(new BigDecimal("3"), 70L, "slice", new BigDecimal("60.000")), portion);
        assertEquals(new BigDecimal("60.000"), entry.amount());
        assertEquals("slice", entry.unit().name());
    }

    @Test
    void defaultPortionFallsBackToOneServingThenToOneHundred() {
        assertEquals(new DefaultPortion(new BigDecimal("100"), null, null, new BigDecimal("100.000")),
                service.defaultPortion(7L));

        cheese.setServingSize(new BigDecimal("30"));

        assertEquals(new DefaultPortion(new BigDecimal("30"), null, null, new BigDecimal("30.000")),
                service.defaultPortion(7L));
    }

    @Test
    void aUnitWithoutAQuantityMeansOneOfThatUnit() {
        EntryResponse entry = service.create(new EntryRequest(7L, null, null, 70L, null));

        assertEquals(new BigDecimal("1.000"), entry.quantity());
        assertEquals(new BigDecimal("20.000"), entry.amount());
    }

    @Test
    void refusesInvalidEntries() {
        assertBadRequest(new EntryRequest(null, null, BigDecimal.ONE, null, null), "productId is required");
        assertBadRequest(new EntryRequest(7L, null, BigDecimal.ONE, 99L, null), "Unit 99 does not belong to product 7");
        assertBadRequest(new EntryRequest(7L, null, BigDecimal.ZERO, null, null),
                "quantity must be at least 0.001 and at most 100000");
        assertBadRequest(new EntryRequest(7L, null, new BigDecimal("0.0001"), null, null),
                "quantity must be at least 0.001 and at most 100000");
        assertBadRequest(new EntryRequest(7L, null, new BigDecimal("10000"), 70L, null),
                "The portion must be above 0 and at most 100000 g or ml");
        assertBadRequest(new EntryRequest(7L, null, BigDecimal.ONE, null, "x".repeat(51)),
                "mealLabel must be at most 50 characters");
    }

    @Test
    void updateReplacesTimePortionAndLabel() {
        ConsumptionEntry entry = new ConsumptionEntry(cheese);
        entry.setConsumedAt(NOW);
        entry.setPortion(new BigDecimal("100"), null);
        entry.setMealLabel("lunch");
        when(entryRepository.findById(5L)).thenReturn(Optional.of(entry));

        EntryResponse updated = service.update(5L, new EntryRequest(
                null, Instant.parse("2026-12-07T12:00:00Z"), new BigDecimal("1"), 70L, null));

        assertEquals(Instant.parse("2026-12-07T12:00:00Z"), updated.consumedAt());
        assertEquals(new BigDecimal("20.000"), updated.amount());
        assertNull(updated.mealLabel());
    }

    @Test
    void updateNeedsTimeAndQuantityAndKeepsTheProduct() {
        ConsumptionEntry entry = new ConsumptionEntry(cheese);
        when(entryRepository.findById(5L)).thenReturn(Optional.of(entry));

        assertThrows(BadRequestException.class,
                () -> service.update(5L, new EntryRequest(null, null, BigDecimal.ONE, null, null)));
        assertThrows(BadRequestException.class,
                () -> service.update(5L, new EntryRequest(null, NOW, null, null, null)));
        assertThrows(BadRequestException.class,
                () -> service.update(5L, new EntryRequest(8L, NOW, BigDecimal.ONE, null, null)));
    }

    @Test
    void answersNotFoundForAMissingEntry() {
        when(entryRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.get(404L));
        assertThrows(NotFoundException.class, () -> service.delete(404L));
    }

    @Test
    void listsADayInTheConfiguredZone() {
        when(entryRepository.findAllByConsumedAtGreaterThanEqualAndConsumedAtLessThanOrderByConsumedAtAscIdAsc(
                any(), any())).thenReturn(List.of());

        service.listDay(LocalDate.of(2026, 7, 1));
        service.listDay(null);

        // Summer time in Warsaw is UTC+2, winter time UTC+1.
        verify(entryRepository).findAllByConsumedAtGreaterThanEqualAndConsumedAtLessThanOrderByConsumedAtAscIdAsc(
                Instant.parse("2026-06-30T22:00:00Z"), Instant.parse("2026-07-01T22:00:00Z"));
        verify(entryRepository).findAllByConsumedAtGreaterThanEqualAndConsumedAtLessThanOrderByConsumedAtAscIdAsc(
                Instant.parse("2026-12-06T23:00:00Z"), Instant.parse("2026-12-07T23:00:00Z"));
    }

    private void assertBadRequest(EntryRequest request, String message) {
        BadRequestException exception = assertThrows(BadRequestException.class, () -> service.create(request));
        assertEquals(message, exception.getMessage());
    }
}
