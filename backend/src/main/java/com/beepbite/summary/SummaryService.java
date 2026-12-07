package com.beepbite.summary;

import com.beepbite.targets.TargetPeriod;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SummaryService {
    private final SummaryRepository summaryRepository;
    private final Clock clock;
    private final ZoneId userZone;

    public SummaryService(SummaryRepository summaryRepository, Clock clock, ZoneId userZone) {
        this.summaryRepository = summaryRepository;
        this.clock = clock;
        this.userZone = userZone;
    }

    /** The summary of one day in the configured zone. Without a date, today. */
    @Transactional(readOnly = true)
    public DailySummary daily(LocalDate date) {
        LocalDate day = date == null ? LocalDate.now(clock.withZone(userZone)) : date;
        Instant from = day.atStartOfDay(userZone).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(userZone).toInstant();
        List<DailySummary.NutrientSummary> nutrients = summaryRepository
                .sumNutrients(from, to, TargetPeriod.DAILY)
                .stream()
                .map(row -> new DailySummary.NutrientSummary(
                        row.nutrient(),
                        row.consumed(),
                        row.min(),
                        row.max(),
                        TargetStatus.of(row.consumed(), row.min(), row.max()),
                        row.entriesWithoutValue()))
                .toList();
        return new DailySummary(day, summaryRepository.countEntries(from, to), nutrients);
    }
}
