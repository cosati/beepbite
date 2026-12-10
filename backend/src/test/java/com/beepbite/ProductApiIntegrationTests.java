package com.beepbite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.beepbite.consumption.EntryResponse;
import com.beepbite.product.ProductPage;
import com.beepbite.product.ProductResponse;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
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
 * Product editing and search against the real database. Needs the PostgreSQL from
 * deploy/docker-compose.dev.yml (CI starts one). Products get a random tag in their name, so runs
 * do not see each other's data. Entries are logged in 1998, away from the days the app shows.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProductApiIntegrationTests {
    private static final String LONG_AGO = "1998-06-01T12:00:00Z";

    @Autowired
    private TestRestTemplate rest;

    private final String tag = "it" + UUID.randomUUID().toString().substring(0, 8);

    @Test
    void editsAProductAndKeepsItsEntriesInStep() {
        ProductResponse cheese = create(tag + " cheese", null, List.of(unit("slice", 20), unit("block", 200)));
        long sliceId = unitId(cheese, "slice");
        EntryResponse entry = logEntry(cheese.id(), 2, sliceId);
        assertEquals(0, new BigDecimal("40").compareTo(entry.amount()));

        Map<String, Object> update = values(tag + " cheddar", "Dairy Farm", 30);
        update.put("units", List.of(
                Map.of("id", sliceId, "name", "thin slice", "amount", 25),
                Map.of("name", "cube", "amount", 10)));
        ResponseEntity<ProductResponse> updated = put(cheese.id(), update, ProductResponse.class);

        assertEquals(HttpStatus.OK, updated.getStatusCode());
        ProductResponse product = updated.getBody();
        assertEquals(tag + " cheddar", product.name());
        assertEquals("Dairy Farm", product.brand());
        assertTrue(product.userEdited());
        // The unused block is removed, the slice renamed and resized, the cube added.
        assertEquals(List.of("cube", "thin slice"), product.units().stream().map(ProductResponse.Unit::name).toList());
        assertEquals(sliceId, unitId(product, "thin slice"));

        EntryResponse after = rest.getForObject("/api/entries/" + entry.id(), EntryResponse.class);
        assertEquals(0, new BigDecimal("2").compareTo(after.quantity()));
        assertEquals(0, new BigDecimal("50").compareTo(after.amount()));
        // 50 g at 30 g protein per 100 g, from the product's current values.
        assertEquals(0, new BigDecimal("15").compareTo(after.nutrients().protein()));
    }

    @Test
    void refusesToRemoveAUnitThatEntriesUse() {
        ProductResponse cheese = create(tag + " cheese", null, List.of(unit("slice", 20)));
        logEntry(cheese.id(), 1, unitId(cheese, "slice"));

        Map<String, Object> update = values(cheese.name(), null, 25);
        update.put("units", List.of());
        ResponseEntity<Map<String, Object>> answer = put(cheese.id(), update, new ParameterizedTypeReference<>() { });

        assertEquals(HttpStatus.CONFLICT, answer.getStatusCode());
        assertEquals("The portion \"slice\" is used by 1 entry and cannot be removed", answer.getBody().get("message"));
        assertEquals(1, rest.getForObject("/api/products/" + cheese.id(), ProductResponse.class).units().size());
    }

    @Test
    void letsANewUnitTakeTheNameOfARemovedOne() {
        ProductResponse bread = create(tag + " bread", null, List.of(unit("slice", 30)));

        Map<String, Object> update = values(bread.name(), null, 9);
        update.put("units", List.of(Map.of("name", "slice", "amount", 35)));
        ResponseEntity<ProductResponse> answer = put(bread.id(), update, ProductResponse.class);

        assertEquals(HttpStatus.OK, answer.getStatusCode());
        assertEquals(0, new BigDecimal("35").compareTo(answer.getBody().units().get(0).amount()));
    }

    @Test
    void swapsUnitNamesAndRenamesAUnitToMakeRoomForANewOne() {
        ProductResponse cake = create(tag + " cake", null, List.of(unit("slice", 80), unit("piece", 40)));
        long sliceId = unitId(cake, "slice");
        long pieceId = unitId(cake, "piece");
        EntryResponse entry = logEntry(cake.id(), 1, sliceId);

        // The two units swap names, and one of them also changes its amount.
        Map<String, Object> swap = values(cake.name(), null, 5);
        swap.put("units", List.of(
                Map.of("id", sliceId, "name", "piece", "amount", 90),
                Map.of("id", pieceId, "name", "slice", "amount", 40)));
        ResponseEntity<ProductResponse> swapped = put(cake.id(), swap, ProductResponse.class);
        assertEquals(HttpStatus.OK, swapped.getStatusCode());
        assertEquals(sliceId, unitId(swapped.getBody(), "piece"));
        assertEquals(pieceId, unitId(swapped.getBody(), "slice"));
        EntryResponse after = rest.getForObject("/api/entries/" + entry.id(), EntryResponse.class);
        assertEquals(0, new BigDecimal("90").compareTo(after.amount()));

        // A unit is renamed and a new unit takes its old name.
        Map<String, Object> rename = values(cake.name(), null, 5);
        rename.put("units", List.of(
                Map.of("id", sliceId, "name", "big piece", "amount", 90),
                Map.of("id", pieceId, "name", "slice", "amount", 40),
                Map.of("name", "piece", "amount", 20)));
        ResponseEntity<ProductResponse> renamed = put(cake.id(), rename, ProductResponse.class);
        assertEquals(HttpStatus.OK, renamed.getStatusCode());
        assertEquals(sliceId, unitId(renamed.getBody(), "big piece"));
        assertEquals(List.of("big piece", "piece", "slice"),
                renamed.getBody().units().stream().map(ProductResponse.Unit::name).sorted().toList());
    }

    @Test
    void refusesToEditTheWaterProductOrChangeTheBaseUnit() {
        ProductResponse water = rest.getForObject("/api/products/water", ProductResponse.class);
        assertEquals(HttpStatus.CONFLICT, put(water.id(), values("Water", null, 0), String.class).getStatusCode());

        ProductResponse milk = create(tag + " milk", null, List.of());
        Map<String, Object> update = values(milk.name(), null, 3);
        update.put("baseUnit", "MILLILITER");
        ResponseEntity<Map<String, Object>> answer = put(milk.id(), update, new ParameterizedTypeReference<>() { });
        assertEquals(HttpStatus.BAD_REQUEST, answer.getStatusCode());
        assertEquals("baseUnit cannot change: the product is measured in GRAM", answer.getBody().get("message"));
    }

    @Test
    void searchesByNameBrandAndBarcodeNewestFirstInPages() {
        String barcode = randomEan13();
        ProductResponse apple = create(tag + " apple", null, List.of());
        ProductResponse pear = create("Pear", tag + " orchard", List.of());
        ProductResponse plum = createWithBarcode("Plum " + tag, barcode);

        ProductPage all = search("query=" + tag);
        assertEquals(List.of(plum.id(), pear.id(), apple.id()), all.items().stream().map(item -> item.id()).toList());
        assertFalse(all.hasMore());

        ProductPage first = search("query=" + tag.toUpperCase() + "&size=2");
        assertEquals(2, first.items().size());
        assertTrue(first.hasMore());
        ProductPage second = search("query=" + tag + "&size=2&page=1");
        assertEquals(List.of(apple.id()), second.items().stream().map(item -> item.id()).toList());

        assertEquals(List.of(plum.id()), search("query=" + barcode).items().stream().map(item -> item.id()).toList());
        // LIKE wildcards in the query are plain characters.
        assertTrue(search("query=" + tag + "%25").items().isEmpty());
        assertTrue(search("query=" + tag.substring(0, 2) + "_" + tag.substring(3)).items().isEmpty());
    }

    @Test
    void refusesATooLargePage() {
        ResponseEntity<String> answer = rest.getForEntity("/api/products?size=51", String.class);

        assertEquals(HttpStatus.BAD_REQUEST, answer.getStatusCode());
    }

    private ProductPage search(String parameters) {
        return rest.getForObject("/api/products?" + parameters, ProductPage.class);
    }

    private ProductResponse create(String name, String brand, List<Map<String, Object>> units) {
        Map<String, Object> body = new HashMap<>(Map.of("name", name, "baseUnit", "GRAM", "units", units));
        if (brand != null) {
            body.put("brand", brand);
        }
        return created(body);
    }

    private ProductResponse createWithBarcode(String name, String barcode) {
        return created(Map.of("name", name, "baseUnit", "GRAM", "barcode", barcode));
    }

    private ProductResponse created(Map<String, Object> body) {
        ResponseEntity<ProductResponse> answer = rest.postForEntity("/api/products", body, ProductResponse.class);
        assertEquals(HttpStatus.CREATED, answer.getStatusCode());
        return answer.getBody();
    }

    private EntryResponse logEntry(long productId, int quantity, long unitId) {
        return rest.postForObject("/api/entries",
                Map.of("productId", productId, "quantity", quantity, "unitId", unitId, "consumedAt", LONG_AGO),
                EntryResponse.class);
    }

    private <T> ResponseEntity<T> put(long id, Map<String, Object> body, Class<T> type) {
        return rest.exchange("/api/products/" + id, HttpMethod.PUT, new HttpEntity<>(body), type);
    }

    private <T> ResponseEntity<T> put(long id, Map<String, Object> body, ParameterizedTypeReference<T> type) {
        return rest.exchange("/api/products/" + id, HttpMethod.PUT, new HttpEntity<>(body), type);
    }

    private static Map<String, Object> values(String name, String brand, int protein) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("brand", brand);
        body.put("caloriesPer100", 350);
        body.put("proteinPer100", protein);
        body.put("units", new ArrayList<>());
        return body;
    }

    private static Map<String, Object> unit(String name, int amount) {
        return Map.of("name", name, "amount", amount);
    }

    private static long unitId(ProductResponse product, String name) {
        return product.units().stream().filter(unit -> unit.name().equals(name)).findFirst().orElseThrow().id();
    }

    /** A valid EAN-13 starting with 2 (in-store numbers), random enough not to repeat between runs. */
    private static String randomEan13() {
        StringBuilder digits = new StringBuilder("2");
        for (int i = 0; i < 11; i++) {
            digits.append(ThreadLocalRandom.current().nextInt(10));
        }
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            int digit = digits.charAt(i) - '0';
            sum += i % 2 == 0 ? digit : digit * 3;
        }
        return digits.append((10 - sum % 10) % 10).toString();
    }
}
