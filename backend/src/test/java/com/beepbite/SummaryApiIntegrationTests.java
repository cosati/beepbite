package com.beepbite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.beepbite.consumption.EntryResponse;
import com.beepbite.product.ProductResponse;
import com.beepbite.summary.DailySummary;
import com.beepbite.summary.TargetStatus;
import com.beepbite.targets.Nutrient;
import com.beepbite.targets.TargetResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Runs targets and the daily summary against the real database, so the summary SQL is tested.
 * Entries go on a random past day and are deleted afterwards, and targets are put back, so the
 * test does not depend on or change the data of the dev database.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SummaryApiIntegrationTests {
    @Autowired
    private TestRestTemplate rest;

    private final List<Long> entryIds = new ArrayList<>();
    private final List<TargetResponse> originalTargets = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        entryIds.forEach(id -> rest.delete("/api/entries/" + id));
        originalTargets.forEach(target -> putTarget(target.nutrient(), target.min(), target.max()));
    }

    @Test
    void summarizesADayAgainstItsTargets() {
        // Before 2000, so no real entry of the dev database is on that day.
        LocalDate day = LocalDate.of(1980, 1, 2).plusDays(ThreadLocalRandom.current().nextInt(7000));
        originalTargets.addAll(rest.exchange("/api/targets/daily", HttpMethod.GET, null,
                new ParameterizedTypeReference<List<TargetResponse>>() { }).getBody());

        ProductResponse bread = rest.postForObject("/api/products", Map.of(
                "name", "Summary test bread",
                "baseUnit", "GRAM",
                "caloriesPer100", 200,
                "proteinPer100", 10,
                "saltPer100", 1), ProductResponse.class);
        ProductResponse water = rest.getForObject("/api/products/water", ProductResponse.class);
        // Noon UTC is the same day in Europe/Warsaw.
        addEntry(bread.id(), day + "T08:00:00Z", 150);
        addEntry(bread.id(), day + "T12:00:00Z", 50);
        addEntry(water.id(), day + "T13:00:00Z", 250);
        // 21:30 UTC is still the previous evening in Warsaw, in winter and in summer.
        addEntry(bread.id(), day.minusDays(1) + "T21:30:00Z", 100);
        // 23:30 UTC is already the next day in Warsaw, in winter and in summer.
        addEntry(bread.id(), day + "T23:30:00Z", 100);

        TargetResponse proteinTarget = putTarget(Nutrient.PROTEIN, new BigDecimal("50"), null).getBody();
        assertEquals(0, new BigDecimal("50").compareTo(proteinTarget.min()));
        putTarget(Nutrient.SALT, null, new BigDecimal("1.5"));
        putTarget(Nutrient.CALORIES, new BigDecimal("300"), new BigDecimal("500"));
        putTarget(Nutrient.WATER, null, null);

        DailySummary summary = rest.getForObject("/api/summary/daily?date=" + day, DailySummary.class);

        assertEquals(day, summary.date());
        assertEquals(3, summary.entryCount());
        assertEquals(Nutrient.values().length, summary.nutrients().size());
        assertNutrient(summary, Nutrient.CALORIES, "400", TargetStatus.IN_RANGE, 0);
        assertNutrient(summary, Nutrient.PROTEIN, "20", TargetStatus.BELOW_MIN, 0);
        assertNutrient(summary, Nutrient.SALT, "2", TargetStatus.ABOVE_MAX, 0);
        // The bread does not give water, the water product does.
        assertNutrient(summary, Nutrient.WATER, "250", TargetStatus.NO_TARGET, 2);
        assertNutrient(summary, Nutrient.FAT, "0", TargetStatus.NO_TARGET, 2);

        DailySummary dayBefore = rest.getForObject(
                "/api/summary/daily?date=" + day.minusDays(1), DailySummary.class);
        assertEquals(1, dayBefore.entryCount());
        assertNutrient(dayBefore, Nutrient.PROTEIN, "10", TargetStatus.BELOW_MIN, 0);
    }

    @Test
    void refusesAMinAboveTheMax() {
        ResponseEntity<Map<String, Object>> response = rest.exchange("/api/targets/daily/FAT", HttpMethod.PUT,
                new HttpEntity<>(Map.of("min", 80, "max", 60)), new ParameterizedTypeReference<>() { });

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("min must not be above max", response.getBody().get("message"));
    }

    private void addEntry(long productId, String consumedAt, int grams) {
        EntryResponse entry = rest.postForObject("/api/entries",
                Map.of("productId", productId, "consumedAt", consumedAt, "quantity", grams), EntryResponse.class);
        entryIds.add(entry.id());
    }

    private ResponseEntity<TargetResponse> putTarget(Nutrient nutrient, BigDecimal min, BigDecimal max) {
        Map<String, BigDecimal> body = new HashMap<>();
        body.put("min", min);
        body.put("max", max);
        ResponseEntity<TargetResponse> response = rest.exchange("/api/targets/daily/" + nutrient, HttpMethod.PUT,
                new HttpEntity<>(body), TargetResponse.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        if (min == null && max == null) {
            assertNull(response.getBody().min());
        }
        return response;
    }

    private static void assertNutrient(DailySummary summary, Nutrient nutrient, String consumed,
            TargetStatus status, long entriesWithoutValue) {
        DailySummary.NutrientSummary line = summary.nutrients().stream()
                .filter(candidate -> candidate.nutrient() == nutrient)
                .findFirst()
                .orElseThrow();
        assertEquals(0, new BigDecimal(consumed).compareTo(line.consumed()), nutrient + " consumed");
        assertEquals(status, line.status(), nutrient + " status");
        assertEquals(entriesWithoutValue, line.entriesWithoutValue(), nutrient + " entries without value");
    }
}
