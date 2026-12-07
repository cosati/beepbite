package com.beepbite.targets;

import com.beepbite.common.BadRequestException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TargetService {
    /** Upper bound for a min or max (kcal or g). */
    static final BigDecimal MAX_VALUE = new BigDecimal("100000");

    private final TargetRepository targetRepository;

    public TargetService(TargetRepository targetRepository) {
        this.targetRepository = targetRepository;
    }

    /** One line per nutrient, in summary order, with null bounds where no target is set. */
    @Transactional(readOnly = true)
    public List<TargetResponse> listDaily() {
        Map<Nutrient, Target> targets = new EnumMap<>(Nutrient.class);
        targetRepository.findAllByPeriod(TargetPeriod.DAILY).forEach(target -> targets.put(target.getNutrient(), target));
        return Arrays.stream(Nutrient.values())
                .map(nutrient -> Optional.ofNullable(targets.get(nutrient))
                        .map(TargetResponse::from)
                        .orElseGet(() -> TargetResponse.none(nutrient)))
                .toList();
    }

    /** Sets the daily target of a nutrient. Both bounds null removes it. */
    @Transactional
    public TargetResponse setDaily(Nutrient nutrient, TargetRequest request) {
        BigDecimal min = bound("min", request.min());
        BigDecimal max = bound("max", request.max());
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new BadRequestException("min must not be above max");
        }
        Optional<Target> existing = targetRepository.findByNutrientAndPeriod(nutrient, TargetPeriod.DAILY);
        if (min == null && max == null) {
            existing.ifPresent(targetRepository::delete);
            return TargetResponse.none(nutrient);
        }
        Target target = existing.orElseGet(() -> new Target(nutrient, TargetPeriod.DAILY));
        target.setBounds(min, max);
        return TargetResponse.from(targetRepository.save(target));
    }

    private static BigDecimal bound(String name, BigDecimal value) {
        if (value == null) {
            return null;
        }
        // The database keeps 2 decimals.
        BigDecimal rounded = value.setScale(2, RoundingMode.HALF_UP);
        if (rounded.signum() < 0 || rounded.compareTo(MAX_VALUE) > 0) {
            throw new BadRequestException(name + " must be between 0 and " + MAX_VALUE.toPlainString());
        }
        return rounded;
    }
}
