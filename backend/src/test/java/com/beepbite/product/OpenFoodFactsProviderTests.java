package com.beepbite.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.beepbite.product.exception.ProviderUnavailableException;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OpenFoodFactsProviderTests {
    private static final String BASE_URL = "https://off.test";
    private static final String USER_AGENT = "BeepBite/1.0 (test)";
    private static final Barcode BARCODE = Barcode.parse("4006381333931");

    @Test
    void mapsProductNutrientsAndSodiumToSaltAndSetsUserAgent() {
        ProviderFixture fixture = createFixture();
        fixture.server()
                .expect(requestTo(BASE_URL + "/api/v2/product/4006381333931.json"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "product": {
                            "product_name": "Oat drink",
                            "brands": "Example Foods",
                            "product_quantity_unit": "ml",
                            "nutriments": {
                              "energy-kcal_100ml": 46.5,
                              "proteins_100ml": 1.2,
                              "fat_100ml": 1.5,
                              "carbohydrates_100ml": 6.7,
                              "sodium_100ml": 0.4,
                              "water_100ml": 89
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        Product product = fixture.provider().findByBarcode(BARCODE).orElseThrow();

        assertEquals("Oat drink", product.getName());
        assertEquals("Example Foods", product.getBrand());
        assertEquals("OPENFOODFACTS", product.getSource());
        assertEquals(BaseUnit.MILLILITER, product.getBaseUnit());
        assertEquals(new BigDecimal("46.5"), product.getCaloriesPer100());
        assertEquals(new BigDecimal("1.00"), product.getSaltPer100());
        assertEquals(new BigDecimal("89"), product.getWaterPer100());
        assertFalse(product.isIncomplete());
        fixture.server().verify();
    }

    @Test
    void treatsStatusZeroAsNotFound() {
        ProviderFixture fixture = createFixture();
        fixture.server()
                .expect(requestTo(BASE_URL + "/api/v2/product/4006381333931.json"))
                .andRespond(withSuccess("""
                  {"status":0,"status_verbose":"product not found"}
                  """, MediaType.APPLICATION_JSON));

        Optional<Product> result = fixture.provider().findByBarcode(BARCODE);

        assertTrue(result.isEmpty());
        fixture.server().verify();
    }

    @Test
    void treatsNotFoundHttpResponseAsNotFound() {
        ProviderFixture fixture = createFixture();
        fixture.server()
                .expect(requestTo(BASE_URL + "/api/v2/product/4006381333931.json"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertTrue(fixture.provider().findByBarcode(BARCODE).isEmpty());
        fixture.server().verify();
    }

    @Test
    void treatsRateLimitAsProviderUnavailable() {
        ProviderFixture fixture = createFixture();
        fixture.server()
                .expect(requestTo(BASE_URL + "/api/v2/product/4006381333931.json"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThrows(ProviderUnavailableException.class, () -> fixture.provider().findByBarcode(BARCODE));
        fixture.server().verify();
    }

    private ProviderFixture createFixture() {
      RestClient.Builder builder = RestClient.builder()
          .baseUrl(BASE_URL)
          .defaultHeader("User-Agent", USER_AGENT);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
      OpenFoodFactsProvider provider = new OpenFoodFactsProvider(builder.build(), new OpenFoodFactsProductMapper());
        return new ProviderFixture(server, provider);
    }

    private record ProviderFixture(MockRestServiceServer server, OpenFoodFactsProvider provider) {
    }
}