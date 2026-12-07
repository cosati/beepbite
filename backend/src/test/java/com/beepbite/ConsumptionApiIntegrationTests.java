package com.beepbite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.beepbite.consumption.DefaultPortion;
import com.beepbite.consumption.EntryResponse;
import com.beepbite.product.ProductResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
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
 * Runs the API against the real database: Flyway migrations, the built-in water product, manual
 * products and the entry lifecycle. Needs the PostgreSQL from deploy/docker-compose.dev.yml (CI
 * starts one).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConsumptionApiIntegrationTests {
    @Autowired
    private TestRestTemplate rest;

    @Test
    void waterQuickAddAddsAGlassToToday() {
        ProductResponse water = rest.getForObject("/api/products/water", ProductResponse.class);
        assertEquals("Water", water.name());
        assertEquals("BUILTIN", water.source());
        ProductResponse.Unit glass = water.units().stream()
                .filter(unit -> unit.name().equals("glass")).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("250").compareTo(glass.amount()));

        ResponseEntity<EntryResponse> created = rest.postForEntity("/api/entries",
                Map.of("productId", water.id(), "unitId", glass.id()), EntryResponse.class);

        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        EntryResponse entry = created.getBody();
        assertNotNull(entry);
        assertEquals(0, new BigDecimal("250").compareTo(entry.amount()));
        assertEquals(0, new BigDecimal("250").compareTo(entry.nutrients().water()));
        List<EntryResponse> today = rest.exchange("/api/entries", HttpMethod.GET, null,
                new ParameterizedTypeReference<List<EntryResponse>>() { }).getBody();
        assertTrue(today.stream().anyMatch(listed -> listed.id().equals(entry.id())));
    }

    @Test
    void manualProductEntriesCanBeEditedAndDeleted() {
        ResponseEntity<ProductResponse> createdProduct = rest.postForEntity("/api/products", Map.of(
                "name", "Integration cheese",
                "baseUnit", "GRAM",
                "proteinPer100", 25,
                "caloriesPer100", 350,
                "units", List.of(Map.of("name", "slice", "amount", 20))), ProductResponse.class);
        assertEquals(HttpStatus.CREATED, createdProduct.getStatusCode());
        ProductResponse cheese = createdProduct.getBody();
        long sliceId = cheese.units().get(0).id();

        EntryResponse entry = rest.postForObject("/api/entries",
                Map.of("productId", cheese.id(), "quantity", 2, "unitId", sliceId, "mealLabel", "breakfast"),
                EntryResponse.class);
        assertEquals(0, new BigDecimal("10").compareTo(entry.nutrients().protein()));

        DefaultPortion portion = rest.getForObject(
                "/api/products/" + cheese.id() + "/default-portion", DefaultPortion.class);
        assertEquals(0, new BigDecimal("2").compareTo(portion.quantity()));
        assertEquals("slice", portion.unitName());

        ResponseEntity<EntryResponse> updated = rest.exchange("/api/entries/" + entry.id(), HttpMethod.PUT,
                new HttpEntity<>(Map.of("consumedAt", "2026-12-07T12:00:00Z", "quantity", 50)), EntryResponse.class);
        assertEquals(HttpStatus.OK, updated.getStatusCode());
        assertEquals(0, new BigDecimal("50").compareTo(updated.getBody().amount()));
        assertEquals(null, updated.getBody().unit());

        rest.delete("/api/entries/" + entry.id());
        assertEquals(HttpStatus.NOT_FOUND,
                rest.getForEntity("/api/entries/" + entry.id(), String.class).getStatusCode());
    }

    @Test
    void errorResponsesCarryTheReason() {
        ResponseEntity<Map<String, Object>> response = rest.exchange("/api/products", HttpMethod.POST,
                new HttpEntity<>(Map.of("baseUnit", "GRAM")), new ParameterizedTypeReference<>() { });

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("name is required", response.getBody().get("message"));
    }
}
