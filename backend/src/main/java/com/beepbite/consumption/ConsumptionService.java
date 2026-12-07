package com.beepbite.consumption;

import com.beepbite.common.BadRequestException;
import com.beepbite.common.NotFoundException;
import com.beepbite.product.Product;
import com.beepbite.product.ProductService;
import com.beepbite.product.ProductUnit;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConsumptionService {
    static final BigDecimal DEFAULT_AMOUNT = new BigDecimal("100");
    /** Upper bound for a quantity and for its amount in g or ml (100 kg or 100 l). */
    static final BigDecimal MAX_AMOUNT = new BigDecimal("100000");
    static final int MAX_MEAL_LABEL_LENGTH = 50;

    private final ConsumptionEntryRepository entryRepository;
    private final ProductService productService;
    private final Clock clock;
    private final ZoneId userZone;

    public ConsumptionService(
            ConsumptionEntryRepository entryRepository,
            ProductService productService,
            Clock clock,
            ZoneId userZone) {
        this.entryRepository = entryRepository;
        this.productService = productService;
        this.clock = clock;
        this.userZone = userZone;
    }

    @Transactional
    public EntryResponse create(EntryRequest request) {
        if (request.productId() == null) {
            throw new BadRequestException("productId is required");
        }
        Product product = productService.findProduct(request.productId());
        ProductUnit unit = findUnit(product, request.unitId());
        BigDecimal quantity = request.quantity();
        if (quantity == null) {
            if (unit != null) {
                quantity = BigDecimal.ONE;
            } else {
                Portion portion = defaultPortionFor(product);
                quantity = portion.quantity();
                unit = portion.unit();
            }
        }

        ConsumptionEntry entry = new ConsumptionEntry(product);
        entry.setConsumedAt(request.consumedAt() == null ? clock.instant() : request.consumedAt());
        applyPortion(entry, quantity, unit);
        entry.setMealLabel(mealLabel(request.mealLabel()));
        return EntryResponse.from(entryRepository.save(entry));
    }

    @Transactional
    public EntryResponse update(long id, EntryRequest request) {
        ConsumptionEntry entry = findEntry(id);
        if (request.productId() != null && !request.productId().equals(entry.getProduct().getId())) {
            throw new BadRequestException("The product of an entry cannot be changed. Delete it and add a new one");
        }
        if (request.consumedAt() == null) {
            throw new BadRequestException("consumedAt is required");
        }
        if (request.quantity() == null) {
            throw new BadRequestException("quantity is required");
        }
        entry.setConsumedAt(request.consumedAt());
        applyPortion(entry, request.quantity(), findUnit(entry.getProduct(), request.unitId()));
        entry.setMealLabel(mealLabel(request.mealLabel()));
        return EntryResponse.from(entryRepository.saveAndFlush(entry));
    }

    @Transactional
    public void delete(long id) {
        entryRepository.delete(findEntry(id));
    }

    @Transactional(readOnly = true)
    public EntryResponse get(long id) {
        return EntryResponse.from(findEntry(id));
    }

    /** Entries of one day in the configured zone, oldest first. Without a date, today. */
    @Transactional(readOnly = true)
    public List<EntryResponse> listDay(LocalDate date) {
        LocalDate day = date == null ? LocalDate.now(clock.withZone(userZone)) : date;
        Instant from = day.atStartOfDay(userZone).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(userZone).toInstant();
        return entryRepository.findAllByConsumedAtGreaterThanEqualAndConsumedAtLessThanOrderByConsumedAtAscIdAsc(
                        from, to)
                .stream()
                .map(EntryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public DefaultPortion defaultPortion(long productId) {
        Portion portion = defaultPortionFor(productService.findProduct(productId));
        return DefaultPortion.of(portion.quantity(), portion.unit());
    }

    private Portion defaultPortionFor(Product product) {
        Optional<ConsumptionEntry> last = entryRepository.findFirstByProduct_IdOrderByIdDesc(product.getId());
        if (last.isPresent()) {
            return new Portion(last.get().getQuantity(), last.get().getUnit());
        }
        if (product.getServingSize() != null) {
            return new Portion(product.getServingSize(), null);
        }
        return new Portion(DEFAULT_AMOUNT, null);
    }

    private static void applyPortion(ConsumptionEntry entry, BigDecimal requestedQuantity, ProductUnit unit) {
        // The database keeps 3 decimals. Round first, so 0.0001 is refused instead of stored as 0.
        BigDecimal quantity = requestedQuantity.setScale(3, RoundingMode.HALF_UP);
        if (quantity.signum() <= 0 || quantity.compareTo(MAX_AMOUNT) > 0) {
            throw new BadRequestException("quantity must be at least 0.001 and at most " + MAX_AMOUNT.toPlainString());
        }
        BigDecimal amount = Portions.amount(quantity, unit);
        if (amount.signum() <= 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new BadRequestException(
                    "The portion must be above 0 and at most " + MAX_AMOUNT.toPlainString() + " g or ml");
        }
        entry.setPortion(quantity, unit);
    }

    private static ProductUnit findUnit(Product product, Long unitId) {
        if (unitId == null) {
            return null;
        }
        return product.getUnits().stream()
                .filter(unit -> unitId.equals(unit.getId()))
                .findFirst()
                .orElseThrow(() -> new BadRequestException(
                        "Unit " + unitId + " does not belong to product " + product.getId()));
    }

    private static String mealLabel(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String label = value.strip();
        if (label.length() > MAX_MEAL_LABEL_LENGTH) {
            throw new BadRequestException("mealLabel must be at most " + MAX_MEAL_LABEL_LENGTH + " characters");
        }
        return label;
    }

    private ConsumptionEntry findEntry(long id) {
        return entryRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Entry " + id + " does not exist"));
    }

    private record Portion(BigDecimal quantity, ProductUnit unit) {
    }
}
