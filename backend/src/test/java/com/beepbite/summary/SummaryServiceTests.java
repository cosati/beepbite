package com.beepbite.summary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.beepbite.targets.Nutrient;
import com.beepbite.targets.TargetPeriod;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class SummaryServiceTests {
    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");
    // 23:30 UTC on 6 December is already 7 December in Warsaw.
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-06T23:30:00Z"), ZoneOffset.UTC);

    private final SummaryRepository repository = mock(SummaryRepository.class);
    private final SummaryService service = new SummaryService(repository, CLOCK, WARSAW);

    @Test
    void todayIsCountedInTheConfiguredZone() {
        Instant from = Instant.parse("2026-12-06T23:00:00Z");
        Instant to = Instant.parse("2026-12-07T23:00:00Z");
        when(repository.sum(from, to, TargetPeriod.DAILY)).thenReturn(new SummaryRepository.Totals(4, List.of(
                new SummaryRepository.NutrientRow(Nutrient.PROTEIN, new BigDecimal("30.00"), 1,
                        new BigDecimal("120.00"), null))));

        DailySummary summary = service.daily(null);

        assertEquals(LocalDate.of(2026, 12, 7), summary.date());
        assertEquals("Europe/Warsaw", summary.timezone());
        assertEquals(4, summary.entryCount());
        DailySummary.NutrientSummary protein = summary.nutrients().get(0);
        assertEquals(TargetStatus.BELOW_MIN, protein.status());
        assertEquals(1, protein.entriesWithoutValue());
    }

    @Test
    void aGivenDateIsUsedAsIs() {
        when(repository.sum(any(), any(), any())).thenReturn(new SummaryRepository.Totals(0, List.of()));

        DailySummary summary = service.daily(LocalDate.of(2026, 7, 1));

        assertEquals(LocalDate.of(2026, 7, 1), summary.date());
        // Summer time: the day starts at 22:00 UTC the evening before.
        verify(repository).sum(Instant.parse("2026-06-30T22:00:00Z"),
                Instant.parse("2026-07-01T22:00:00Z"), TargetPeriod.DAILY);
    }
}
