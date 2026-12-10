package com.beepbite.product;

import com.beepbite.common.BadRequestException;
import com.beepbite.common.ConflictException;
import com.beepbite.common.NotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
    /** The most products one list page holds. */
    public static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_QUERY_LENGTH = 100;

    private final ProductRepository productRepository;
    private final ProductUnitRepository productUnitRepository;
    private final UnknownBarcodeCache unknownBarcodeCache;

    public ProductService(ProductRepository productRepository, ProductUnitRepository productUnitRepository,
            UnknownBarcodeCache unknownBarcodeCache) {
        this.productRepository = productRepository;
        this.productUnitRepository = productUnitRepository;
        this.unknownBarcodeCache = unknownBarcodeCache;
    }

    @Transactional
    public ProductResponse createManual(ManualProductRequest request) {
        BaseUnit baseUnit = required(request.baseUnit(), "baseUnit");
        Product product = new Product(requiredText(request.name(), "name", 255), MANUAL_SOURCE, baseUnit);
        applyValues(product, request);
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

    /**
     * Products whose name, brand or barcode contains {@code query} (ignoring case), newest first.
     * An empty query lists every product. {@code page} counts from 0.
     */
    @Transactional(readOnly = true)
    public ProductPage search(String query, int page, int size) {
        if (page < 0) {
            throw new BadRequestException("page must be at least 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        String text = query == null ? "" : query.strip();
        if (text.length() > MAX_QUERY_LENGTH) {
            throw new BadRequestException("query must be at most " + MAX_QUERY_LENGTH + " characters");
        }
        String pattern = "%" + escapeLike(text) + "%";
        // One more than a page, to know whether another page follows.
        List<Product> found = productRepository.search(pattern, size + 1, (long) page * size);
        List<ProductListItem> items = found.stream().limit(size).map(ProductListItem::from).toList();
        return new ProductPage(items, page, size, found.size() > size);
    }

    /**
     * Replaces a product's values and named units, and marks it user-edited so provider lookups
     * never overwrite it. Entries keep their quantity: a unit with a new amount changes the amount
     * in g or ml of the entries that use it.
     */
    @Transactional
    public ProductResponse update(long id, ProductUpdateRequest request) {
        Product product = findProduct(id);
        if (product.getBuiltinKey() != null) {
            throw new ConflictException("The built-in product " + product.getName() + " cannot be edited");
        }
        if (request.baseUnit() != null && request.baseUnit() != product.getBaseUnit()) {
            throw new BadRequestException("baseUnit cannot change: the product is measured in "
                    + product.getBaseUnit());
        }
        product.setName(requiredText(request.name(), "name", 255));
        applyValues(product, request);
        try {
            replaceUnits(product, request.units());
            return ProductResponse.from(productRepository.saveAndFlush(product));
        } catch (DataIntegrityViolationException exception) {
            // Only a concurrent change gets here, such as an entry logged with a removed unit.
            throw new ConflictException("The product changed while it was saved. Reload it and try again");
        }
    }

    /** Sets everything but the name, the base unit and the units, then marks the product user-edited. */
    private static void applyValues(Product product, ProductValues values) {
        // 100 ml of a dense liquid (syrup, honey) can hold more than 100 g of a nutrient.
        BigDecimal maxGrams = product.getBaseUnit() == BaseUnit.GRAM ? MAX_GRAMS_PER_100_G : MAX_GRAMS_PER_100_ML;
        product.setBrand(optionalText(values.brand(), "brand", 255));
        product.setCaloriesPer100(nutrient(values.caloriesPer100(), "caloriesPer100", MAX_CALORIES_PER_100));
        product.setProteinPer100(nutrient(values.proteinPer100(), "proteinPer100", maxGrams));
        product.setFatPer100(nutrient(values.fatPer100(), "fatPer100", maxGrams));
        product.setCarbohydratesPer100(nutrient(values.carbohydratesPer100(), "carbohydratesPer100", maxGrams));
        product.setSaltPer100(nutrient(values.saltPer100(), "saltPer100", maxGrams));
        product.setWaterPer100(nutrient(values.waterPer100(), "waterPer100", maxGrams));
        product.setSugarsPer100(nutrient(values.sugarsPer100(), "sugarsPer100", maxGrams));
        product.setSaturatedFatPer100(nutrient(values.saturatedFatPer100(), "saturatedFatPer100", maxGrams));
        product.setFiberPer100(nutrient(values.fiberPer100(), "fiberPer100", maxGrams));
        product.setServingSize(values.servingSize() == null ? null : portion(values.servingSize(), "servingSize"));
        product.setUserEdited(true);
        product.refreshIncomplete();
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
            String name = unitName(unit.name(), names);
            product.addUnit(new ProductUnit(name, portion(required(unit.amount(), "unit amount"), "unit amount")));
        }
    }

    /** Keeps, renames, resizes, adds and removes units to match the request. */
    private void replaceUnits(Product product, List<ProductUpdateRequest.Unit> requested) {
        List<ProductUpdateRequest.Unit> units = requested == null ? List.of() : requested;
        Map<Long, ProductUnit> existing = new HashMap<>();
        product.getUnits().forEach(unit -> existing.put(unit.getId(), unit));

        Set<String> names = new HashSet<>();
        Map<Long, ProductUpdateRequest.Unit> kept = new HashMap<>();
        List<ProductUnit> added = new ArrayList<>();
        for (ProductUpdateRequest.Unit unit : units) {
            if (unit == null) {
                throw new BadRequestException("units must not contain null");
            }
            String name = unitName(unit.name(), names);
            BigDecimal amount = portion(required(unit.amount(), "unit amount"), "unit amount");
            if (unit.id() == null) {
                added.add(new ProductUnit(name, amount));
            } else if (!existing.containsKey(unit.id())) {
                throw new BadRequestException("Unit " + unit.id() + " does not belong to product " + product.getId());
            } else if (kept.put(unit.id(), new ProductUpdateRequest.Unit(unit.id(), name, amount)) != null) {
                throw new BadRequestException("Unit " + unit.id() + " is listed twice");
            }
        }

        // Check everything before changing anything.
        List<ProductUnit> removed = new ArrayList<>();
        for (ProductUnit unit : existing.values()) {
            if (!kept.containsKey(unit.getId())) {
                long entries = productUnitRepository.countEntriesUsing(unit.getId());
                if (entries > 0) {
                    throw new ConflictException("The portion \"" + unit.getName() + "\" is used by " + entries
                            + (entries == 1 ? " entry" : " entries") + " and cannot be removed");
                }
                removed.add(unit);
            }
        }
        for (ProductUpdateRequest.Unit change : kept.values()) {
            ProductUnit unit = existing.get(change.id());
            if (unit.getAmount().compareTo(change.amount()) != 0) {
                BigDecimal largest = productUnitRepository.largestEntryQuantity(unit.getId())
                        .multiply(change.amount());
                if (largest.compareTo(MAX_PORTION) > 0) {
                    throw new BadRequestException("With " + change.amount().toPlainString() + " per \""
                            + change.name() + "\", an entry would be above " + MAX_PORTION.toPlainString()
                            + " g or ml");
                }
            }
        }

        // The database checks unique names row by row, and Hibernate writes inserts before updates.
        // So write in steps: removals, renamed units under a temporary name, the final names and
        // amounts, then the new units. Units may then swap names or take a removed unit's name.
        product.getUnits().removeAll(removed);
        productRepository.flush();
        boolean renamed = false;
        for (ProductUpdateRequest.Unit change : kept.values()) {
            ProductUnit unit = existing.get(change.id());
            if (!unit.getName().equals(change.name())) {
                unit.setName(UUID.randomUUID().toString());
                renamed = true;
            }
        }
        if (renamed) {
            productRepository.flush();
        }
        for (ProductUpdateRequest.Unit change : kept.values()) {
            ProductUnit unit = existing.get(change.id());
            unit.setName(change.name());
            if (unit.getAmount().compareTo(change.amount()) != 0) {
                unit.setAmount(change.amount());
                // Flushes the units first (flushAutomatically).
                productUnitRepository.updateEntryAmounts(unit.getId(), change.amount());
            }
        }
        productRepository.flush();
        added.forEach(product::addUnit);
    }

    /** A trimmed unit name that is not yet in {@code names} (ignoring case). Adds it there. */
    private static String unitName(String value, Set<String> names) {
        String name = requiredText(value, "unit name", 100);
        if (!names.add(name.toLowerCase(Locale.ROOT))) {
            throw new BadRequestException("Unit name \"" + name + "\" is used twice");
        }
        return name;
    }

    /** Escapes LIKE wildcards with backslashes, PostgreSQL's default escape character. */
    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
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
