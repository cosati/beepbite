package com.beepbite.product;

import com.beepbite.product.exception.ProductProviderException;
import com.beepbite.product.exception.ProviderUnavailableException;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class OpenFoodFactsProvider implements ProductProvider {
    private static final String PROVIDER_NAME = "open-food-facts";

    private final RestClient restClient;
    private final OpenFoodFactsProductMapper productMapper;

    public OpenFoodFactsProvider(
            @Qualifier("openFoodFactsRestClient") RestClient restClient,
            OpenFoodFactsProductMapper productMapper) {
        this.restClient = restClient;
        this.productMapper = productMapper;
    }

    @Override
    public String name() {
        return PROVIDER_NAME;
    }

    @Override
    public Optional<Product> findByBarcode(Barcode barcode) {
        OpenFoodFactsProductMapper.ApiResponse response;
        try {
            response = restClient.get()
                    .uri("/api/v2/product/{barcode}.json", barcode.value())
                    .retrieve()
                .body(OpenFoodFactsProductMapper.ApiResponse.class);
        } catch (RestClientResponseException exception) {
            int status = exception.getStatusCode().value();
            if (status == 404) {
                return Optional.empty();
            }
            if (status == 429 || status >= 500) {
                throw new ProviderUnavailableException("Open Food Facts returned HTTP " + status, exception);
            }
            throw new ProductProviderException("Open Food Facts returned HTTP " + status, exception);
        } catch (ResourceAccessException exception) {
            throw new ProviderUnavailableException("Open Food Facts request failed", exception);
        } catch (RestClientException exception) {
            throw new ProductProviderException("Open Food Facts response could not be read", exception);
        }

        if (response == null || response.status() == null) {
            throw new ProductProviderException("Open Food Facts returned an invalid response");
        }
        if (response.status() == 0) {
            return Optional.empty();
        }
        if (response.status() != 1 || response.product() == null) {
            throw new ProductProviderException("Open Food Facts returned an invalid product response");
        }

        return Optional.of(productMapper.toProduct(barcode, response.product()));
    }
}