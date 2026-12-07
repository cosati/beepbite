package com.beepbite.product;

import com.beepbite.common.BadRequestException;
import com.beepbite.common.ConflictException;
import com.beepbite.common.NotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {
    public static final String MANUAL_SOURCE = "MANUAL";
    public static final String WATER_KEY = "WATER";

    private static final BigDecimal MAX_CALORIES_PER_100 = new BigDecimal("1000");
    private static final BigDecimal MAX_GRAMS_PER_100_G = new BigDecimal("100");
    private static final BigDecimal MAX_GRAMS_PER_100_ML = new BigDecimal("200");
    private static final BigDecimal MAX_PORTION = new BigDecimal("100000");

    private final ProductRepository productRepository;
    private final UnknownBarcodeCache unknownBarcodeCache;

    public ProductService(ProductRepository productRepository, UnknownBarcodeCache unknownBarcodeCache) {
        this.productRepository = productRepository;
        this.unknownBarcodeCache = unknownBarcodeCache;
    }

    @Transactional
    public ProductResponse createManual(ManualProductRequest request) {
        BaseUnit baseUnit = required(request.baseUnit(), "baseUnit");
        Product product = new Product(requiredText(request.name(), "name", 255), MANUAL_SOURCE, baseUnit);
        // 100 ml of a dense liquid (syrup, honey) can hold more than 100 g of a nutrient.
        BigDecimal maxGrams = baseUnit == BaseUnit.GRAM ? MAX_GRAMS_PER_100_G : MAX_GRAMS_PER_100_ML;
        product.setBrand(optionalText(request.brand(), "brand", 255));
        product.setCaloriesPer100(nutrient(request.caloriesPer100(), "caloriesPer100", MAX_CALORIES_PER_100));
        product.setProteinPer100(nutrient(request.proteinPer100(), "proteinPer100", maxGrams));
        product.setFatPer100(nutrient(request.fatPer100(), "fatPer100", maxGrams));
        product.setCarbohydratesPer100(nutrient(request.carbohydratesPer100(), "carbohydratesPer100", maxGrams));
        product.setSaltPer100(nutrient(request.saltPer100(), "saltPer100", maxGrams));
        product.setWaterPer100(nutrient(request.waterPer100(), "waterPer100", maxGrams));
        product.setSugarsPer100(nutrient(request.sugarsPer100(), "sugarsPer100", maxGrams));
        product.setSaturatedFatPer100(nutrient(request.saturatedFatPer100(), "saturatedFatPer100", maxGrams));
        product.setFiberPer100(nutrient(request.fiberPer100(), "fiberPer100", maxGrams));
        product.setServingSize(request.servingSize() == null ? null : portion(request.servingSize(), "servingSize"));
        product.setUserEdited(true);
        product.refreshIncomplete();
        addUnits(product, request.units());

        Barcode barcode = optionalBarcode(request.barcode());
        product.setBarcode(barcode);
        if (barcode != null && productRepository.findByBarcode(barcode).isPresent()) {
            throw new ConflictException("A product with barcode " + barcode.value() + " already exists");
        }

        Product saved;
        try {
            saved = productRepository.saveAndFlush(product);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("A product with this barcode already exists");
        }
        if (barcode != null) {
            unknownBarcodeCache.forget(barcode);
        }
        return ProductResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(long id) {
        return ProductResponse.from(findProduct(id));
    }

    @Transactional(readOnly = true)
    public ProductResponse water() {
        return productRepository.findByBuiltinKey(WATER_KEY)
                .map(ProductResponse::from)
                .orElseThrow(() -> new NotFoundException("The built-in water product is missing"));
    }

    /** Loads a product or answers 404. */
    public Product findProduct(long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Product " + id + " does not exist"));
    }

    private static void addUnits(Product product, List<ManualProductRequest.Unit> units) {
        if (units == null) {
            return;
        }
        Set<String> names = new HashSet<>();
        for (ManualProductRequest.Unit unit : units) {
            if (unit == null) {
                throw new BadRequestException("units must not contain null");
            }
            String name = requiredText(unit.name(), "unit name", 100);
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                throw new BadRequestException("Unit name \"" + name + "\" is used twice");
            }
            product.addUnit(new ProductUnit(name, portion(required(unit.amount(), "unit amount"), "unit amount")));
        }
    }

    private static Barcode optionalBarcode(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Barcode.parse(value);
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException(exception.getMessage());
        }
    }

    private static BigDecimal nutrient(BigDecimal value, String field, BigDecimal max) {
        if (value == null) {
            return null;
        }
        if (value.signum() < 0 || value.compareTo(max) > 0) {
            throw new BadRequestException(field + " must be between 0 and " + max.toPlainString());
        }
        return value;
    }

    private static BigDecimal portion(BigDecimal value, String field) {
        // The database keeps 3 decimals. Round first, so 0.0004 is refused instead of stored as 0.
        BigDecimal rounded = value.setScale(3, RoundingMode.HALF_UP);
        if (rounded.signum() <= 0 || rounded.compareTo(MAX_PORTION) > 0) {
            throw new BadRequestException(field + " must be at least 0.001 and at most " + MAX_PORTION.toPlainString());
        }
        return rounded;
    }

    private static <T> T required(T value, String field) {
        if (value == null) {
            throw new BadRequestException(field + " is required");
        }
        return value;
    }

    private static String requiredText(String value, String field, int maxLength) {
        String text = optionalText(value, field, maxLength);
        if (text == null) {
            throw new BadRequestException(field + " is required");
        }
        return text;
    }

    private static String optionalText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        if (text.length() > maxLength) {
            throw new BadRequestException(field + " must be at most " + maxLength + " characters");
        }
        return text;
    }
}
