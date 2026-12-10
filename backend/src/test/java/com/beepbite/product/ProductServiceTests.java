package com.beepbite.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.beepbite.common.BadRequestException;
import com.beepbite.common.ConflictException;
import com.beepbite.common.NotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProductServiceTests {
    private final ProductRepository productRepository = mock(ProductRepository.class);
    private final UnknownBarcodeCache unknownBarcodeCache =
            new UnknownBarcodeCache(Duration.ofHours(1), Clock.systemUTC());
    private final ProductUnitRepository productUnitRepository = mock(ProductUnitRepository.class);
    private final ProductService service =
            new ProductService(productRepository, productUnitRepository, unknownBarcodeCache);

    @BeforeEach
    void saveReturnsTheProduct() {
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(productRepository.findByBarcode(any())).thenReturn(Optional.empty());
    }

    @Test
    void createsAManualUserEditedProductWithUnits() {
        ProductResponse product = service.createManual(new ManualProductRequest(
                "  Cheese ", "Dairy Farm", null, BaseUnit.GRAM,
                new BigDecimal("350"), new BigDecimal("25"), new BigDecimal("27"), new BigDecimal("1.5"),
                new BigDecimal("1.8"), null, null, null, null,
                new BigDecimal("30"),
                List.of(new ManualProductRequest.Unit("slice", new BigDecimal("20")),
                        new ManualProductRequest.Unit("block", new BigDecimal("200")))));

        assertEquals("Cheese", product.name());
        assertEquals("MANUAL", product.source());
        assertTrue(product.userEdited());
        assertFalse(product.incomplete());
        assertNull(product.barcode());
        assertEquals(List.of("slice", "block"), product.units().stream().map(ProductResponse.Unit::name).toList());
        assertEquals(new BigDecimal("30.000"), product.servingSize());
    }

    @Test
    void marksAProductWithoutCoreNutrientsIncomplete() {
        ProductResponse product = service.createManual(request("Mystery", null, null));

        assertTrue(product.incomplete());
    }

    @Test
    void normalizesTheBarcodeAndClearsItsCachedMiss() {
        Barcode barcode = Barcode.parse("0036000291452");
        unknownBarcodeCache.recordMiss(barcode);

        ProductResponse product = service.createManual(request("Corn flakes", "036000291452", null));

        assertEquals("0036000291452", product.barcode());
        assertFalse(unknownBarcodeCache.isKnownMiss(barcode));
    }

    @Test
    void refusesABarcodeThatIsAlreadyUsed() {
        Barcode barcode = Barcode.parse("4006381333931");
        when(productRepository.findByBarcode(barcode))
                .thenReturn(Optional.of(new Product("Other", "OPENFOODFACTS", BaseUnit.GRAM)));

        assertThrows(ConflictException.class, () -> service.createManual(request("Copy", "4006381333931", null)));
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    void refusesInvalidInput() {
        assertBadRequest(request(" ", null, null), "name is required");
        assertBadRequest(request("Bad code", "4006381333932", null), "Barcode has an invalid check digit");
        assertBadRequest(new ManualProductRequest("No unit", null, null, null, null, null, null, null, null, null,
                null, null, null, null, null), "baseUnit is required");
        assertBadRequest(new ManualProductRequest("Negative", null, null, BaseUnit.GRAM, null,
                new BigDecimal("-1"), null, null, null, null, null, null, null, null, null),
                "proteinPer100 must be between 0 and 100");
        assertBadRequest(new ManualProductRequest("Too rich", null, null, BaseUnit.GRAM, new BigDecimal("1200"),
                null, null, null, null, null, null, null, null, null, null),
                "caloriesPer100 must be between 0 and 1000");
        assertBadRequest(request("Twice", null, List.of(
                        new ManualProductRequest.Unit("Slice", BigDecimal.TEN),
                        new ManualProductRequest.Unit("slice ", BigDecimal.ONE))),
                "Unit name \"slice\" is used twice");
        assertBadRequest(request("Empty unit", null, List.of(new ManualProductRequest.Unit("cup", BigDecimal.ZERO))),
                "unit amount must be at least 0.001 and at most 100000");
        assertBadRequest(request("Tiny unit", null,
                        List.of(new ManualProductRequest.Unit("grain", new BigDecimal("0.0004")))),
                "unit amount must be at least 0.001 and at most 100000");
    }

    @Test
    void roundsUnitAmountsToThreeDecimals() {
        ProductResponse product = service.createManual(request("Pills", null,
                List.of(new ManualProductRequest.Unit("pill", new BigDecimal("0.12345")))));

        assertEquals(new BigDecimal("0.123"), product.units().get(0).amount());
    }

    @Test
    void allowsMoreThan100GramsPer100MlForDenseLiquids() {
        ManualProductRequest syrup = new ManualProductRequest("Syrup", null, null, BaseUnit.MILLILITER,
                new BigDecimal("420"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("110"),
                null, null, new BigDecimal("105"), null, null, null, null);
        ManualProductRequest solid = new ManualProductRequest("Sugar", null, null, BaseUnit.GRAM,
                null, null, null, new BigDecimal("110"), null, null, null, null, null, null, null);

        assertEquals(new BigDecimal("110"), service.createManual(syrup).carbohydratesPer100());
        assertBadRequest(solid, "carbohydratesPer100 must be between 0 and 100");
    }

    @Test
    void answersNotFoundForAnUnknownProduct() {
        when(productRepository.findById(42L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.get(42L));
    }

    @Test
    void refusesToEditABuiltInProduct() {
        Product water = new Product("Water", "BUILTIN", BaseUnit.MILLILITER);
        setField(water, "builtinKey", "WATER");
        when(productRepository.findById(1L)).thenReturn(Optional.of(water));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> service.update(1L, update("Water", BaseUnit.MILLILITER, List.of())));
        assertEquals("The built-in product Water cannot be edited", exception.getMessage());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    void marksAnEditedProviderProductUserEditedAndChecksItsValues() {
        Product flakes = new Product("Flakes", "OPENFOODFACTS", BaseUnit.GRAM);
        when(productRepository.findById(5L)).thenReturn(Optional.of(flakes));

        ProductResponse edited = service.update(5L, update(" Corn flakes ", null, List.of()));

        assertEquals("Corn flakes", edited.name());
        assertEquals("OPENFOODFACTS", edited.source());
        assertTrue(edited.userEdited());
        assertTrue(edited.incomplete());

        BadRequestException tooRich = assertThrows(BadRequestException.class, () -> service.update(5L,
                new ProductUpdateRequest("Flakes", null, null, new BigDecimal("1001"), null, null, null, null,
                        null, null, null, null, null, List.of())));
        assertEquals("caloriesPer100 must be between 0 and 1000", tooRich.getMessage());
        assertThrows(BadRequestException.class, () -> service.update(5L, update(" ", null, List.of())));
    }

    @Test
    void refusesUnitsThatAreNotTheProducts() {
        Product flakes = new Product("Flakes", "MANUAL", BaseUnit.GRAM);
        when(productRepository.findById(5L)).thenReturn(Optional.of(flakes));

        BadRequestException foreign = assertThrows(BadRequestException.class, () -> service.update(5L,
                update("Flakes", null, List.of(new ProductUpdateRequest.Unit(99L, "bowl", BigDecimal.TEN)))));
        assertEquals("Unit 99 does not belong to product null", foreign.getMessage());

        BadRequestException twice = assertThrows(BadRequestException.class, () -> service.update(5L,
                update("Flakes", null, List.of(
                        new ProductUpdateRequest.Unit(null, "Bowl", BigDecimal.TEN),
                        new ProductUpdateRequest.Unit(null, "bowl", BigDecimal.ONE)))));
        assertEquals("Unit name \"bowl\" is used twice", twice.getMessage());
    }

    @Test
    void checksSearchPagesAndEscapesWildcards() {
        when(productRepository.search(any(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyLong())).thenReturn(List.of());

        ProductPage page = service.search(" 50%_off\\ ", 2, 10);

        assertEquals(2, page.page());
        assertFalse(page.hasMore());
        verify(productRepository).search("%50\\%\\_off\\\\%", 11, 20L);
        assertThrows(BadRequestException.class, () -> service.search(null, -1, 10));
        assertThrows(BadRequestException.class, () -> service.search(null, 0, 51));
        assertThrows(BadRequestException.class, () -> service.search("x".repeat(101), 0, 10));
    }

    private static ProductUpdateRequest update(String name, BaseUnit baseUnit, List<ProductUpdateRequest.Unit> units) {
        return new ProductUpdateRequest(name, null, baseUnit, null, null, null, null, null, null, null, null, null,
                null, units);
    }

    private static void setField(Object target, String name, Object value) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void assertBadRequest(ManualProductRequest request, String message) {
        BadRequestException exception = assertThrows(BadRequestException.class, () -> service.createManual(request));
        assertEquals(message, exception.getMessage());
    }

    private static ManualProductRequest request(String name, String barcode, List<ManualProductRequest.Unit> units) {
        return new ManualProductRequest(name, null, barcode, BaseUnit.GRAM,
                null, null, null, null, null, null, null, null, null, null, units);
    }
}
